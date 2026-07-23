package com.midrange.scraper;

import com.meilisearch.sdk.Index;
import com.meilisearch.sdk.model.*;
import com.midrange.scraper.model.*;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class IndexAll extends AbstractIndexer {

    private Index tempIndex;

    private final AtomicInteger pageCounter = new AtomicInteger(0);

    @SuppressWarnings({"unused", "FieldCanBeLocal"})
    private final CommandAll commandAll;

    public IndexAll(CommandAll commandAll) {
        this.commandAll = commandAll;
    }

    private void setupIndex() {
        DateParser.getInstance()
                  .deleteBadDateFile();

        log.atInfo()
           .log("Using Meilisearch version {}", getClient().getVersion());

        log.atInfo()
           .log("Setting up index");

        cancelTasks();
        waitForTasks();

        Arrays.stream(getClient().getIndexes()
                                 .getResults())
              .filter(i -> Constants.TEMP_INDEX_ID.equals(i.getUid()))
              .findFirst()
              .ifPresent(this::deleteIndex);

        log.atInfo()
           .log("Creating new temp index");
        waitForTask(getClient().createIndex(Constants.TEMP_INDEX_ID, Fields.ID));

        configureIndex();

        log.atInfo()
           .log("Creating database");
        getPersistenceManager().create();
        log.atInfo()
           .log("Database created");
    }

    private void configureIndex() {
        log.atInfo()
           .log("Configuring temp index");
        var configData = new ConfigurationData();

        var typoTolerance = new TypoTolerance()
                .setEnabled(Boolean.FALSE);

        var index = getIndex();

        var settings = index.getSettings();

        settings.setDictionary(configData.getDictionary())
                .setStopWords(configData.getStopWords())
                .setSearchableAttributes(configData.getSearchableAttributes())
                .setSortableAttributes(configData.getSortableAttributes())
                .setFilterableAttributes(configData.getFilterableAttributes())
                .setDistinctAttribute(configData.getDistinctAttributes())
                .setSynonyms(new HashMap<>(configData.getSynonyms()))
                .setSearchCutoffMs(1500)
                .setPagination(new Pagination(1000))
                .setFilterableAttributesConfig(getFilterableAttributesConfig())
                .setTypoTolerance(typoTolerance)
                .setNonSeparatorTokens(configData.getNonSeperatorTokens());

        index.updateSettings(settings);
        log.atInfo()
           .log("Temp index configured");
    }

    private FilterableAttributesConfig[] getFilterableAttributesConfig() {
        var listnameAttributesFilter = new FilterableAttributesFilter();
        listnameAttributesFilter.setComparison(Boolean.FALSE);
        listnameAttributesFilter.setEquality(Boolean.TRUE);
        var listnameAttributesFeatures = new FilterableAttributesFeatures();
        listnameAttributesFeatures.setFacetSearch(Boolean.TRUE);
        listnameAttributesFeatures.setFilter(listnameAttributesFilter);
        var listnameAttributesConfig = FilterableAttributesConfig.simple(Fields.LISTNAME);
        listnameAttributesConfig.setFeatures(listnameAttributesFeatures);

        var sequenceAttributesFilter = new FilterableAttributesFilter();
        sequenceAttributesFilter.setComparison(Boolean.TRUE);
        sequenceAttributesFilter.setEquality(Boolean.FALSE);
        var sequenceAttributesFeatures = new FilterableAttributesFeatures();
        sequenceAttributesFeatures.setFacetSearch(Boolean.FALSE);
        sequenceAttributesFeatures.setFilter(sequenceAttributesFilter);
        var timestampAttributesConfig = FilterableAttributesConfig.simple(Fields.SEQUENCE);
        timestampAttributesConfig.setFeatures(sequenceAttributesFeatures);

        var yearAttributesFilter = new FilterableAttributesFilter();
        yearAttributesFilter.setComparison(Boolean.TRUE);
        yearAttributesFilter.setEquality(Boolean.TRUE);
        var yearAttributesFeatures = new FilterableAttributesFeatures();
        yearAttributesFeatures.setFacetSearch(Boolean.TRUE);
        yearAttributesFeatures.setFilter(yearAttributesFilter);
        var yearAttributesConfig = FilterableAttributesConfig.simple(Fields.YEAR);
        yearAttributesConfig.setFeatures(yearAttributesFeatures);

        return new FilterableAttributesConfig[]{listnameAttributesConfig,
                timestampAttributesConfig, yearAttributesConfig};
    }

    @Override
    protected Index getIndex() {
        if (tempIndex == null) {
            tempIndex = getClient().getIndex(Constants.TEMP_INDEX_ID);
        }

        return tempIndex;
    }

    public void execute() {
        setupIndex();

        runTimedFunction("Process months", () -> {
            try (var paths = Files.list(getRootDir())) {
                paths.filter(Files::isDirectory)
                     .filter(this::isIndexable)
                     .sorted(DIRECTORY_COMPARATOR)
                     .forEach(this::processMonths);
                waitForTasks();
            } catch (IOException e) {
                throw new IndexingException(e);
            }
        });

        log.atInfo()
           .log("{} pages indexed", pageCounter.get());

        completeIndexing();
    }

    private void completeIndexing() {
        if (isTestMode()) {
            log.atInfo()
               .log("Test mode, exiting early");
            return;
        }

        waitForTasks();

        deleteIndex(Constants.INDEX_ID);

        log.atInfo()
           .log("Swapping temporary index to main index");
        var swapParms = new SwapIndexesParams()
                .setIndexes(new String[]{Constants.TEMP_INDEX_ID, Constants.INDEX_ID})
                .setRename(true);

        waitForTask(getClient().swapIndexes(new SwapIndexesParams[]{swapParms}));

        compactIndex();

        snapshot();

        var stats = getClient().getStats();
        log.atInfo()
           .log("Database is {} mb", stats.getDatabaseSize() / (1024 * 1024));
    }

    private void snapshot() {
        log.atInfo()
           .log("Creating a snapshot");
        runTimedFunction("Snapshot", () -> waitForTask(getClient().createSnapshot()));
    }

    private void processMonths(Path listPath) {
        log.atInfo()
           .log("Processing list {}", listPath);
        try (var months = Files.list(listPath)) {
            months.filter(Files::isDirectory)
                  .filter(IndexAll::isIndexableMonthDir)
                  .sorted(DIRECTORY_COMPARATOR)
                  .forEach(this::indexDir);
        } catch (IOException e) {
            throw new IndexingException(e);
        }
    }

    private void indexDir(Path dir) {
        try (var itemStream = Files.list(dir)) {
            var pages = itemStream
                    .filter(PageParser::isMessageFile)
                    .map(f -> getPageParser().parse(f))
                    .filter(excludePage)
                    .sorted(Comparator.comparing(Page::messageNumber))
                    .toList();

            if (!pages.isEmpty()) {
                pageCounter.addAndGet(pages.size());
                if (!isTestMode()) {
                    indexPages(pages);
                }
            } else {
                log.atInfo()
                   .log("No pages to index in {}", dir);
            }
        } catch (IOException e) {
            cancelTasks();
            throw new IndexingException(e);
        }
    }
}

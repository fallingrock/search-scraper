package com.midrange.scraper;

import com.meilisearch.sdk.Index;
import com.meilisearch.sdk.model.*;
import com.midrange.scraper.model.*;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class IndexAll extends Indexer {

    private Index tempIndex;

    private final AtomicInteger pageCounter = new AtomicInteger(0);

    @SuppressWarnings({"unused", "FieldCanBeLocal"})
    private final CommandAll commandAll;

    public IndexAll(CommandAll commandAll) {
        this.commandAll = commandAll;
    }

    private void setupIndex() {
        log.atInfo().log("Setting up index");
        var client = getClient();

        log.atInfo().log("Using Meilisearch version {}", client.getVersion());

        cancelTasks();
        waitForTasks();

        Arrays.stream(client.getIndexes().getResults())
              .filter(i -> Constants.TEMP_INDEX_ID.equals(i.getUid()))
              .findFirst()
              .ifPresent(i -> {
                  log.atInfo().log("Deleting {}", i.getUid());
                  waitForTask(client.deleteIndex(i.getUid()));
              });

        log.atInfo().log("Creating new temp index");
        waitForTask(client.createIndex(Constants.TEMP_INDEX_ID, Fields.ID));

        configureIndex();

        log.atInfo().log("Creating database");
        getPersistenceManager().create();
        log.atInfo().log("Database created");
    }

    private void configureIndex() {
        log.atInfo().log("Configuring temp index");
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
                .setTypoTolerance(typoTolerance);

        index.updateSettings(settings);
        log.atInfo().log("Temp index configured");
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
        yearAttributesFilter.setEquality(Boolean.FALSE);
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

    @SneakyThrows
    public void execute() {
        setupIndex();

        var start = Instant.now();
        try (var paths = Files.list(getRootDir())) {
            paths.filter(Files::isDirectory)
                 .filter(this::isIndexable)
                 .sorted(DIRECTORY_COMPARATOR)
                 .forEach(this::processMonths);
        }

        waitForTasks();

        var end = Instant.now();
        var duration = Duration.between(start, end);

        log.atInfo().log("{} pages indexed in {} min, {} sec", pageCounter.get(),
                duration.toMinutesPart(), duration.toSecondsPart());

        completeIndexing();
    }

    private void completeIndexing() {
        if (isTestMode()) {
            log.atInfo().log("Test mode, exiting early");
            return;
        }

        var client = getClient();

        waitForTasks();

        log.atInfo().log("Deleting old index main index");
        waitForTask(client.deleteIndex(Constants.INDEX_ID));

        log.atInfo().log("Swapping temporary index to main index");
        var swapParms = new SwapIndexesParams()
                .setIndexes(new String[]{Constants.TEMP_INDEX_ID, Constants.INDEX_ID})
                .setRename(true);

        waitForTask(client.swapIndexes(new SwapIndexesParams[]{swapParms}));

        compactIndex();

        snapshot();

        var stats = client.getStats();
        log.atInfo().log("Database is {} mb", stats.getDatabaseSize() / (1024 * 1024));
    }

    private void snapshot() {
        var client = getClient();

        log.atInfo().log("Creating a snapshot");
        var start = Instant.now();
        waitForTask(client.createSnapshot());
        var end = Instant.now();

        var duration = Duration.between(start, end);
        log.atInfo().log("Snapshot created in {} min, {} sec", duration.toMinutesPart(), duration.toSecondsPart());
    }

    @SneakyThrows
    private void processMonths(Path listPath) {
        log.atInfo().log("Processing list {}", listPath);
        try (var months = Files.list(listPath)) {
            months.filter(Files::isDirectory)
                  .filter(IndexAll::isIndexableMonthDir)
                  .sorted(DIRECTORY_COMPARATOR)
                  .forEach(this::indexDir);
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
                log.atInfo().log("No pages to index in {}", dir);
            }
        } catch (Exception e) {
            cancelTasks();
            throw new IndexingException(e);
        }
    }
}

package com.midrange.scraper;

import com.meilisearch.sdk.Index;
import com.meilisearch.sdk.model.*;
import com.midrange.scraper.model.*;
import com.midrange.scraper.model.settings.CommandParametersAll;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class IndexAll extends AbstractIndexer {

    private Index tempIndex;

    private final AtomicInteger pageCounter = new AtomicInteger(0);

    @Getter
    private final CommandParametersAll updateSettings;

    public IndexAll(CommandParametersAll updateSettings, ScraperConfig scraperConfig) {
        super(scraperConfig);
        this.updateSettings = updateSettings;
    }

    @Override
    public boolean isUpdateFunction() {
        return true;
    }

    private void setupIndex() {
        log.atInfo()
           .log("Using Meilisearch version {}", getClient().getVersion());

        log.atInfo()
           .log("Setting up index");

        DateParser.getInstance()
                  .deleteBadDateFile();

        cancelTasks();
        waitForTasks();

        Arrays.stream(getClient().getIndexes()
                                 .getResults())
              .filter(IndexAll::isTempIndex)
              .findFirst()
              .ifPresent(this::deleteIndex);

        log.atInfo()
           .log("Creating new temp index");
        waitForTask(getClient().createIndex(Constants.TEMP_INDEX_ID, Fields.ID));

        configureIndex();

        log.atInfo()
           .log("Creating database");
        getHighWaterMarkRepository().create();

        log.atInfo()
           .log("Index setup complete");
    }

    private static boolean isTempIndex(Index index) {
        return Objects.equals(Constants.TEMP_INDEX_ID, index.getUid());
    }

    private void configureIndex() {
        log.atInfo()
           .log("Configuring temp index");
        var configData = new ConfigurationData();

        var typoTolerance = new TypoTolerance()
                .setEnabled(false);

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
                .setNonSeparatorTokens(configData.getNonSeperatorTokens())
                .setEmbedders(createEmbedders());

        index.updateSettings(settings);
        log.atInfo()
           .log("Temp index configured");
    }

    private static final String DOC_TEMPLATE = """
            A message from {{doc.author}} in {{doc.listname}}: {{doc.subject}} {{doc.body}}
            """;

    private HashMap<String, Embedder> createEmbedders() {
        var scraperConfig = getScraperConfig();

        if (!scraperConfig.isEmbedderConfigured()) {
            return new HashMap<>();
        }

        Embedder embedder = Embedder.builder()
                                    .model(scraperConfig.getEmbedderModel())
                                    .source(EmbedderSource.OLLAMA)
                                    .url(scraperConfig.getEmbedderUrl())
                                    .documentTemplate(DOC_TEMPLATE)
                                    .documentTemplateMaxBytes(4096)
                                    .apiKey(scraperConfig.getEmbedderKey())
                                    .build();

        return new HashMap<>(Map.of("default", embedder));
    }

    private FilterableAttributesConfig[] getFilterableAttributesConfig() {

        var listnameAttributesConfig = new FilterableAttributesBuilder(Fields.LISTNAME)
                .withComparison(false)
                .withEquality(true)
                .withFacetSearch(true)
                .build();

        var timestampAttributesConfig = new FilterableAttributesBuilder(Fields.SEQUENCE)
                .withComparison(true)
                .withEquality(false)
                .withFacetSearch(false)
                .build();

        var yearAttributesConfig = new FilterableAttributesBuilder(Fields.YEAR)
                .withComparison(true)
                .withEquality(true)
                .withFacetSearch(true)
                .build();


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

    @Override
    // TODO: Remove before committing
    protected boolean isIndexable(Path dir) {
        return dir.toString()
                  .contains("pctech");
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
                indexPages(pages);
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

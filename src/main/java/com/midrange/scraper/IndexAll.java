package com.midrange.scraper;

import com.meilisearch.sdk.Index;
import com.meilisearch.sdk.model.SwapIndexesParams;
import com.midrange.scraper.config.ScraperConfig;
import com.midrange.scraper.model.Fields;
import com.midrange.scraper.model.MeilisearchSettings;
import com.midrange.scraper.model.Page;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.ObjectUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import static com.midrange.scraper.PageParser.isMessageFile;

@Slf4j
public class IndexAll extends AbstractIndexer {

    private Index tempIndex;

    private final AtomicInteger pageCounter = new AtomicInteger(0);

    private final List<String> includeLists;

    @Getter
    private final String commandName = "all";

    public IndexAll(ScraperConfig scraperConfig, List<String> includeLists) {
        super(scraperConfig);
        this.includeLists = includeLists;
    }

    private void setupIndex() {
        log.info("Setting up index");

        DateParser.deleteBadDateFile();

        cancelTasks();
        waitForTasks();

        Arrays.stream(getClient().getIndexes()
                                 .getResults())
              .filter(IndexAll::isTempIndex)
              .findFirst()
              .ifPresent(this::deleteIndex);

        log.info("Creating new temp index");
        waitForTask(getClient().createIndex(TEMP_INDEX_ID, Fields.ID));

        tempIndex = getIndex();

        var settingsBuilder = new MeilisearchSettings(tempIndex, getScraperConfig());

        settingsBuilder.setStopwordsAddOns(getScraperConfig().getValidLists());

        tempIndex.updateSettings(settingsBuilder.getSettings());

        log.info("Temp index configured");

        log.info("Creating database");
        getHighWaterMarkRepository().create();

        log.info("Index setup complete");
    }

    private static boolean isTempIndex(Index index) {
        return Objects.equals(TEMP_INDEX_ID, index.getUid());
    }

    @Override
    protected Index getIndex() {
        if (tempIndex == null) {
            tempIndex = getClient().getIndex(TEMP_INDEX_ID);
        }

        return tempIndex;
    }

    public void execute() {
        runTimedFunction("Setup Index", this::setupIndex);

        runTimedFunction("Process months", () -> {
            try (var paths = Files.list(getRootDir())) {
                paths.filter(Files::isDirectory)
                     .filter(isIndexable)
                     .filter(this::selectList)
                     .sorted(DIRECTORY_COMPARATOR)
                     .forEach(this::processMonths);
                waitForTasks();
            } catch (IOException e) {
                throw new IndexingException(e);
            }
        });

        log.info("{} pages indexed", pageCounter.get());

        runTimedFunction("Complete indexing", this::completeIndexing);
    }

    private boolean selectList(Path path) {

        var dirName = path.getFileName()
                          .toString();

        return ObjectUtils.isEmpty(includeLists) || includeLists.contains(dirName);
    }

    private void completeIndexing() {
        if (isTestMode()) {
            log.info("Test mode, exiting early");
            return;
        }

        waitForTasks();

        deleteIndex(INDEX_ID);

        log.info("Swapping temporary index to main index");
        var swapParms = new SwapIndexesParams()
                .setIndexes(new String[]{TEMP_INDEX_ID, INDEX_ID})
                .setRename(true);

        waitForTask(getClient().swapIndexes(new SwapIndexesParams[]{swapParms}));

        compactIndex();

        snapshot();

        var stats = getClient().getStats();
        log.info("Database is {} mb", stats.getDatabaseSize() / (1024 * 1024));
    }

    private void snapshot() {
        log.info("Creating a snapshot");
        runTimedFunction("Snapshot", () -> waitForTask(getClient().createSnapshot()));
    }

    private void processMonths(Path listPath) {
        log.info("Processing list {}", listPath);
        try (var months = Files.list(listPath)) {
            months.filter(Files::isDirectory)
                  .filter(isIndexableMonthDir)
                  .sorted(DIRECTORY_COMPARATOR)
                  .forEach(this::indexDir);
        } catch (IOException e) {
            throw new IndexingException(e);
        }
    }

    private void indexDir(Path dir) {
        try (var itemStream = Files.list(dir)) {
            var pages = itemStream
                    .filter(isMessageFile)
                    .map(getPageParser()::parse)
                    .filter(includePage)
                    .filter(Page::bodyNotEmpty)
                    .sorted(Comparator.comparing(Page::messageNumber))
                    .toList();

            if (!pages.isEmpty()) {
                pageCounter.addAndGet(pages.size());
                indexPages(pages);
            } else {
                log.info("No pages to index in {}", dir);
            }
        } catch (IOException e) {
            cancelTasks();
            throw new IndexingException(e);
        }
    }
}

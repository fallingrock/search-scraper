package com.midrange.scraper;

import com.meilisearch.sdk.Client;
import com.meilisearch.sdk.Config;
import com.meilisearch.sdk.Index;
import com.meilisearch.sdk.exceptions.MeilisearchTimeoutException;
import com.meilisearch.sdk.model.CancelTasksQuery;
import com.meilisearch.sdk.model.TaskInfo;
import com.meilisearch.sdk.model.TaskStatus;
import com.meilisearch.sdk.model.TasksQuery;
import com.midrange.scraper.data.HighWaterMarkRepository;
import com.midrange.scraper.model.Constants;
import com.midrange.scraper.model.Page;
import com.midrange.scraper.model.ScraperConfig;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.regex.Pattern;

@Slf4j
@Service
abstract class AbstractIndexer implements Indexer {
    @Getter(AccessLevel.PROTECTED)
    private final ScraperConfig scraperConfig;

    @Getter(AccessLevel.PROTECTED)
    private boolean testMode;

    @Getter(AccessLevel.PROTECTED)
    private final Path rootDir;

    @Getter(value = AccessLevel.PROTECTED, lazy = true)
    private final Client client = createClient();

    @Getter(AccessLevel.PROTECTED)
    private final PageParser pageParser;

    @Getter(value = AccessLevel.PROTECTED, lazy = true)
    private final Index index = getListIndex();

    @Getter(AccessLevel.PROTECTED)
    private final String baseUrl;

    private final String searchUrl;

    private final String adminKey;

    @Setter
    @Getter
    private HighWaterMarkRepository highWaterMarkRepository;

    protected AbstractIndexer(ScraperConfig scraperConfig) {

        if (showInfo()) {
            log.atInfo()
               .log("Loading configuration");
        }

        this.scraperConfig = scraperConfig;

        baseUrl = scraperConfig.getBaseUrl();
        rootDir = Path.of(scraperConfig.getRootDir());
        pageParser = new PageParser(rootDir);
        searchUrl = scraperConfig.getSearchUrl();
        adminKey = scraperConfig.getAdminKey();

    }

    private Client createClient() {
        if (showInfo()) {
            log.atInfo()
               .log("Connecting to host at {}", searchUrl);
        }

        var newClient = new Client(new Config(searchUrl, adminKey));

        if (!newClient.isHealthy()) {
            throw new HostHealthException(searchUrl);
        }

        return newClient;
    }

    protected void deleteIndex(Index index) {
        deleteIndex(index.getUid());
    }

    protected void deleteIndex(String indexId) {
        log.atInfo()
           .log("Deleting index {}", indexId);
        waitForTask(getClient().deleteIndex(indexId));
    }

    public void setTestMode() {
        log.atInfo()
           .log("Test mode enabled");

        testMode = true;
    }

    private Index getListIndex() {
        return getClient().getIndex(Constants.INDEX_ID);
    }

    protected final boolean isIndexable(Path dir) {
        return Files.exists(dir.resolve(Constants.LIST_SENTINEL_FILE));
    }

    protected static final Comparator<Path> DIRECTORY_COMPARATOR = Comparator.comparing(Path::getFileName);

    private static final Pattern MONTH_DIR_EXP = Pattern.compile("^\\d{6}$");

    protected static boolean isIndexableMonthDir(Path monthPath) {
        var m = MONTH_DIR_EXP.matcher(monthPath.getFileName()
                                               .toString());

        return m.matches() && Files.exists(monthPath.resolve(Constants.MONTH_SENTINEL_FILE));
    }

    private static final String EXCLUDE_SUBJECT_EXPR = ".*(?:\\*{3,}\\s*ADMIN:|privacy statement|list guidelines).*";

    private static final Pattern EXCLUDE_SUBJECT_PATTERN = Pattern.compile(EXCLUDE_SUBJECT_EXPR,
            Pattern.CASE_INSENSITIVE);

    protected static final Predicate<Page> includePage =
            page -> !EXCLUDE_SUBJECT_PATTERN.matcher(page.subject())
                                            .matches();

    private static final List<TaskStatus> OUTSTANDING_TASKS = List.of(TaskStatus.ENQUEUED, TaskStatus.PROCESSING);

    private static final String[] OUTSTANDING_TASK_NAMES = OUTSTANDING_TASKS.stream()
                                                                            .map(TaskStatus::toString)
                                                                            .toArray(String[]::new);

    /**
     * Cancel all outstanding tasks
     */
    protected final void cancelTasks() {
        var query = new TasksQuery().setStatuses(OUTSTANDING_TASK_NAMES);
        var tasks = getClient().getTasks(query);
        var count = tasks.getTotal();

        if (count > 0) {
            log.atInfo()
               .log("Canceling {} tasks", count);

            var cancelTasksQuery = new CancelTasksQuery().setStatuses(OUTSTANDING_TASK_NAMES);
            waitForTask(getClient().cancelTasks(cancelTasksQuery));
            log.atInfo()
               .log("Outstanding tasks cancelled");
        } else {
            log.atInfo()
               .log("No outstanding tasks to cancel");
        }
    }

    /**
     * Wait for the specified task to complete
     *
     * @param taskInfo task information from API
     */
    protected final void waitForTask(TaskInfo taskInfo) {
        var continueWaiting = new AtomicBoolean(true);
        while (continueWaiting.get()) {
            try {
                var ta = getClient().getTask(taskInfo.getTaskUid());
                if (OUTSTANDING_TASKS.contains(ta.getStatus())) {
                    sleep(ONE_SECOND);
                } else {
                    continueWaiting.set(false);
                }
            } catch (MeilisearchTimeoutException e) {
                log.atTrace()
                   .log(e.toString());
                sleep(ONE_SECOND);
            }
        }
    }

    /**
     * Wait for all tasks to complete
     */
    protected final void waitForTasks() {
        var lastCount = new AtomicInteger(-1);

        while (lastCount.get() != 0) {
            var query = new TasksQuery().setStatuses(OUTSTANDING_TASK_NAMES);
            var tasks = getClient().getTasks(query);
            var currentCount = tasks.getTotal();

            if (currentCount == 0) {
                return;
            }

            if (currentCount > 0 && currentCount != lastCount.get()) {
                log.atInfo()
                   .log("Waiting for {} tasks to complete", currentCount);
                lastCount.set(currentCount);
            }

            sleep(currentCount);
        }
    }

    /**
     * Sleep for a specific number of ms
     *
     * @param msToSleep ms to sleep, 1000 (1s) if zero
     */
    private static void sleep(int msToSleep) {
        try {
            TimeUnit.MILLISECONDS.sleep(Math.max(msToSleep, ONE_SECOND));
        } catch (InterruptedException e) {
            Thread.currentThread()
                  .interrupt();
        }
    }

    private static final int ONE_SECOND = 1000;

    /**
     * Index a list of pages
     *
     * @param pages to index
     */
    protected void indexPages(List<Page> pages) {
        if (pages.isEmpty()) {
            log.atInfo()
               .log("No pages to index");
            return;
        }

        var lastPage = pages.getLast();

        var items = pages.stream()
                         .sorted(Comparator.comparing(Page::messageNumber))
                         .map(Page::toJson)
                         .toList();

        if (items.isEmpty()) {
            log.atInfo()
               .log("No pages to index from {}/{}", lastPage.listname(), lastPage.month());
            return;
        }

        var documents = new JSONArray()
                .put(items)
                .getJSONArray(0)
                .toString();

        if (!isTestMode()) {
            getIndex().addDocuments(documents);

            getHighWaterMarkRepository().setLastMessageProcessed(lastPage);
        } else {
            log.atInfo()
               .log("Test mode, not indexing");
        }

        log.atInfo()
           .log("Added {} documents from {}/{}", items.size(), lastPage.listname(), lastPage.month());
    }

    /**
     * Compact all indexes
     */
    protected final void compactIndex() {
        if (isTestMode()) {
            log.atInfo()
               .log("Test mode, not compacting indexes");
            return;
        }

        var fragmentation = getFragmentation();
        if (fragmentation > Constants.MAX_FRAGMENTATION) {
            log.atInfo()
               .log("Database fragmentation is {}%", fragmentation);

            runTimedFunction("Compacting indexes", () ->
                    Arrays.stream(getClient().getIndexes()
                                             .getResults())
                          .forEach(index -> {
                              log.atInfo()
                                 .log("\tCompacting index '{}'", index.getUid());
                              waitForTask(index.compact());
                          }));
            log.atInfo()
               .log("Database fragmentation is now {}%", getFragmentation());
        } else {
            log.atInfo()
               .log("Database not sufficently fragmented");
        }
    }

    protected int getFragmentation() {
        var stats = getClient().getStats();

        var databaseSize = stats.getDatabaseSize();
        if (databaseSize == 0) {
            log.atWarn()
               .log("Database size is 0, fragmentation is 0");
            return 0;
        }

        return (int) (100 - ((stats.getUsedDatabaseSize() * 100) / databaseSize));
    }

    protected void runTimedFunction(String name, Runnable function) {
        var start = Instant.now();
        function.run();
        var end = Instant.now();
        var duration = Duration.between(start, end);
        log.atInfo()
           .log("{} executed in {}", name, Utility.formatDuration(duration));
    }

    public void shutdown() {
        log.atDebug()
           .log("No shutdown method");
    }
}

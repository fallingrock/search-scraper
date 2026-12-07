package com.midrange.scraper;

import com.meilisearch.sdk.Client;
import com.meilisearch.sdk.Config;
import com.meilisearch.sdk.Index;
import com.meilisearch.sdk.exceptions.MeilisearchTimeoutException;
import com.meilisearch.sdk.model.CancelTasksQuery;
import com.meilisearch.sdk.model.TaskInfo;
import com.meilisearch.sdk.model.TaskStatus;
import com.meilisearch.sdk.model.TasksQuery;
import com.midrange.scraper.config.ScraperConfig;
import com.midrange.scraper.data.HighWaterMarkRepository;
import com.midrange.scraper.model.Page;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.fallingrock.msutil.GeneralUtils;
import org.json.JSONArray;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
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

    protected static final String MONTH_SENTINEL_FILE = "date.html";
    protected static final String LIST_SENTINEL_FILE = "msgcount.json";
    protected static final String RSS_FILENAME = "maillist.rss";
    protected static final String INDEX_ID = "lists";
    protected static final String TEMP_INDEX_ID = "temp_" + INDEX_ID;
    protected static final int MAX_FRAGMENTATION = 30;

    @Setter
    @Getter
    private HighWaterMarkRepository highWaterMarkRepository;

    protected AbstractIndexer(ScraperConfig scraperConfig) {

        this.scraperConfig = scraperConfig;

        if (showInfo()) {
            log.info("Loading configuration");
        }

        baseUrl = scraperConfig.getBaseUrl();
        rootDir = Path.of(scraperConfig.getRootDir());
        pageParser = new PageParser(rootDir);
        searchUrl = scraperConfig.getSearchUrl();
        adminKey = scraperConfig.getAdminKey();

    }

   private @NonNull Client createClient() {
        if (showInfo()) {
            log.info("Connecting to host at {}", searchUrl);
        }

        var newClient = new Client(new Config(searchUrl, adminKey));

        if (!newClient.isHealthy()) {
            throw new HostHealthException(searchUrl);
        }

        var msVer = GeneralUtils.parseVersion(newClient.getVersion());
        log.info("Using Meilisearch version {}", msVer.getPkgVersion());

        return newClient;
    }

    /**
     * Deletes an index from the database.
     *
     * @param index index to delete
     */
    protected void deleteIndex(Index index) {
        deleteIndex(index.getUid());
    }

    /**
     * Deletes an index from the database.
     *
     * @param indexId index id to delete
     */
    protected void deleteIndex(String indexId) {
        log.info("Deleting index {}", indexId);
        waitForTask(getClient().deleteIndex(indexId));
    }

    public void setTestMode() {
        log.info("Test mode enabled");

        testMode = true;
    }

    private Index getListIndex() {
        return getClient().getIndex(INDEX_ID);
    }

    protected static final Predicate<Path> isIndexable = dir -> Files.exists(dir.resolve(LIST_SENTINEL_FILE));

    protected static final Comparator<Path> DIRECTORY_COMPARATOR = Comparator.comparing(Path::getFileName);

    protected static final Predicate<Path> isIndexableMonthDir = monthPath ->
            monthPath.getFileName()
                     .toString()
                     .chars()
                     .allMatch(Character::isDigit) &&
                    Files.exists(monthPath.resolve(MONTH_SENTINEL_FILE));

    private static final String EXCLUDE_SUBJECT_EXPR = ".*" + Utility.buildMultipleRegex(
            "\\*{3,}\\s*ADMIN:",
            "privacy statement",
            "list guidelines")
            + ".*";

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
            log.info("Canceling {} tasks", count);

            var cancelTasksQuery = new CancelTasksQuery().setStatuses(OUTSTANDING_TASK_NAMES);
            waitForTask(getClient().cancelTasks(cancelTasksQuery));
            log.info("Outstanding tasks cancelled");
        } else {
            log.info("No outstanding tasks to cancel");
        }
    }

    /**
     * Wait for the specified task to complete.
     * NOTE: This assumes the task is being run async.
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
                log.trace(e.toString());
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
                log.info("Waiting for {} tasks to complete", currentCount);
                lastCount.set(currentCount);
            }

            sleep(currentCount);
        }
    }

    /**
     * Sleep for a specific number of ms
     *
     * @param msToSleep ms to sleep, 1000 (1s) if less than 1000.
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
    protected void indexPages(@NonNull List<Page> pages) {
        if (pages.isEmpty()) {
            log.info("No pages to index");
            return;
        }

        var items = pages.stream()
                         .sorted()
                         .map(Page::toJson)
                         .toList();

        var lastPage = pages.getLast();

        var documents = new JSONArray(items).toString();

        if (isTestMode()) {
            log.info("Test mode: not adding {} documents from {}/{}", items.size(), lastPage.listname(),
                     lastPage.yearMonth());
            return;
        }

        getIndex().addDocuments(documents);

        getHighWaterMarkRepository().setLastMessageProcessed(lastPage);

        log.info("Added {} documents from {}/{}", items.size(), lastPage.listname(), lastPage.yearMonth());
    }

    protected boolean isIndexFragmented() {
        return (getFragmentation() > MAX_FRAGMENTATION);
    }

    /**
     * Compact all indexes
     */
    protected final void compactIndex() {
        if (isTestMode()) {
            log.info("Test mode, not compacting indexes");
            return;
        }

        log.info("Database fragmentation is {}%", getFragmentation());

        var indexes = Arrays.stream(getClient().getIndexes()
                                               .getResults());

        runTimedFunction("Compacting indexes", () ->
                indexes.forEach(index -> {
                    log.info("\tCompacting index '{}'", index.getUid());
                    waitForTask(index.compact());
                }));
        log.info("Database fragmentation is now {}%", getFragmentation());
    }

    /**
     * Retrievs the current fragmentation of the database.
     *
     * @return fragmentation percentage
     */
    protected int getFragmentation() {
        var stats = getClient().getStats();

        var databaseSize = stats.getDatabaseSize();
        if (databaseSize == 0) {
            log.warn("Database size is 0, fragmentation is 0");
            return 0;
        }

        return (int) (100 - ((stats.getUsedDatabaseSize() * 100) / databaseSize));
    }

    /**
     * Run a function and log the time it took to execute.
     *
     * @param name     name of the function
     * @param function runnable function
     */
    protected void runTimedFunction(String name, Runnable function) {
        var start = Instant.now();
        function.run();
        log.info("{} executed in {}", name, Utility.formatDuration(start));
    }

    public void shutdown() {
        log.debug("No shutdown method");
    }
}

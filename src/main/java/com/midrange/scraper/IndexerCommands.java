package com.midrange.scraper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.midrange.scraper.data.HighWaterMarkRepository;
import com.midrange.scraper.model.ScraperConfig;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.RandomAccessFile;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

@Slf4j
@Component
public class IndexerCommands {
    private static final File LOCK_FILE = new File("indexer.lock");

    private final HighWaterMarkRepository highWaterMarkRepository;
    private final ScraperConfig scraperConfig;

    @Autowired
    public IndexerCommands(HighWaterMarkRepository highWaterMarkRepository, ScraperConfig scraperConfig) {
        this.highWaterMarkRepository = highWaterMarkRepository;
        this.scraperConfig = scraperConfig;
    }

    @Command(name = "all", description = "Scrape all files")
    public void indexAll(
            @Option(longName = "lists", description = "Comma-separated lists to index (default: all)")
            List<String> lists,
            @Option(shortName = 't', longName = "test",
                    description = "Test mode (skip waiting for task completion, compact, & snapshot)")
            boolean test,
            @Option(shortName = 'v', longName = "verbose", description = "Enable verbose logging")
            boolean verbose) {
        runIndexer(verbose, test, () -> new IndexAll(lists, scraperConfig));
    }

    @Command(name = "new", description = "Scrape only new files based on rss feed")
    public void indexNew(
            @Option(longName = "clean", description = "Clear high watermark database")
            boolean clean,
            @Option(shortName = 't', longName = "test",
                    description = "Test mode (skip waiting for task completion, compact, & snapshot)")
            boolean test,
            @Option(shortName = 'v', longName = "verbose", description = "Enable verbose logging")
            boolean verbose) {
        runIndexer(verbose, test, () -> new IndexNew(clean, scraperConfig));
    }

    @Command(name = "show", description = "Show last message processed")
    public void show(
            @Option(shortName = 'v', longName = "verbose", description = "Enable verbose logging")
            boolean verbose) {
        runIndexer(verbose, false, () -> new IndexerShow(scraperConfig));
    }

    @Command(name = "settings", description = "Display index settings")
    public void settings(
            @Option(shortName = 'v', longName = "verbose", description = "Enable verbose logging")
            boolean verbose) {
        runIndexer(verbose, false, () -> new IndexerSettings(scraperConfig));
    }

    private void runIndexer(boolean verbose, boolean testMode, Supplier<? extends Indexer> indexerFactory) {
        if (verbose) {
            var rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
            rootLogger.setLevel(Level.TRACE);
        }

        log.atInfo()
           .log("{} build {}", IndexerCli.class.toString(), Utility.getApplicationVersion());

        var lockAcquired = false;

        try (var file = new RandomAccessFile(LOCK_FILE, "rw");
             var channel = file.getChannel();
             var lock = channel.tryLock()) {

            if (lock == null) {
                throw new LockException("A scraper session is already running");
            }

            lockAcquired = true;

            var indexer = indexerFactory.get();
            indexer.setHighWaterMarkRepository(highWaterMarkRepository);

            if (testMode) {
                indexer.setTestMode();
            }

            var start = Instant.now();
            indexer.execute();
            indexer.shutdown();

            if (indexer.showInfo()) {
                var duration = Duration.between(start, Instant.now());
                log.atInfo()
                   .log("Index {} finished in {}", indexerFactory.get()
                                                                 .getCommandName(), Utility.formatDuration(duration));
            }
        } catch (Exception e) {
            log.atError()
               .log(e.getMessage(), e);
            System.exit(100);
        } finally {
            if (lockAcquired && !LOCK_FILE.delete()) {
                log.atWarn()
                   .log("Failed to delete lock file {}", LOCK_FILE);
            }
        }
    }
}

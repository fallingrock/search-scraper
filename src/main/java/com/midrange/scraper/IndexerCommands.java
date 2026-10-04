package com.midrange.scraper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.midrange.scraper.config.ScraperConfig;
import com.midrange.scraper.data.HighWaterMarkRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.LoggerFactory;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

import static com.midrange.scraper.Utility.formatDuration;

@Slf4j
@Component
@RequiredArgsConstructor
public class IndexerCommands {
    public static final String TEST_MODE_DESCRIPTION = "Test mode";
    public static final String TEST_OPTION = "test";
    public static final String VERBOSE_DESCRIPTION = "Enable verbose logging";
    public static final String VERBOSE_OPTION = "verbose";

    private final HighWaterMarkRepository highWaterMarkRepository;
    private final ScraperConfig scraperConfig;

    @Command(name = "all", description = "Scrape all files")
    public void indexAll(
            @Option(longName = "lists", description = "Comma-separated lists to index (default: all)")
            List<String> lists,
            @Option(longName = TEST_OPTION, description = TEST_MODE_DESCRIPTION)
            boolean test,
            @Option(longName = VERBOSE_OPTION, description = VERBOSE_DESCRIPTION)
            boolean verbose) {
        runIndexer(verbose, test, new IndexAll(lists, scraperConfig));
    }

    @Command(name = "new", description = "Scrape only new files based on rss feed")
    public void indexNew(
            @Option(longName = "clean", description = "Clear high watermark database")
            boolean clean,
            @Option(longName = TEST_OPTION, description = TEST_MODE_DESCRIPTION)
            boolean test,
            @Option(longName = VERBOSE_OPTION, description = VERBOSE_DESCRIPTION)
            boolean verbose) {
        runIndexer(verbose, test, new IndexNew(clean, scraperConfig));
    }

    @Command(name = "show", description = "Show last message processed")
    public void show(
            @Option(longName = VERBOSE_OPTION, description = VERBOSE_DESCRIPTION)
            boolean verbose) {
        runIndexer(verbose, false, new IndexerShow(scraperConfig));
    }

    @Command(name = "settings", description = "Display index settings")
    public void settings(
            @Option(longName = VERBOSE_OPTION, description = VERBOSE_DESCRIPTION)
            boolean verbose) {
        runIndexer(verbose, false, new IndexerSettings(scraperConfig));
    }

    private void runIndexer(boolean verbose, boolean testMode, Indexer indexer) {
        if (verbose) {
            var rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
            rootLogger.setLevel(Level.TRACE);
        }

        try {
            indexer.setHighWaterMarkRepository(highWaterMarkRepository);

            if (testMode) {
                indexer.setTestMode();
            }

            var start = Instant.now();
            indexer.execute();
            indexer.shutdown();

            if (indexer.showInfo()) {
                log.info("Index {} finished in {}", indexer.getCommandName(), formatDuration(start));
            }
        } catch (Exception e) {
            throw new IndexingException(e);
        }
    }
}

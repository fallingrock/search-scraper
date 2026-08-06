package com.midrange.scraper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import com.midrange.scraper.data.HighWaterMarkRepository;
import com.midrange.scraper.model.ScraperConfig;
import com.midrange.scraper.model.settings.*;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.PropertySource;

import java.io.File;
import java.io.RandomAccessFile;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@SpringBootApplication
@PropertySource("classpath:application.properties")
public class IndexerCli implements CommandLineRunner {
    private static final String COMMAND_ALL = "all";
    private static final String COMMAND_NEW = "new";
    private static final String COMMAND_SHOW = "show";
    private static final String COMMAND_SETTINGS = "settings";

    private static final File LOCK_FILE = new File("indexer.lock");

    private final HighWaterMarkRepository highWaterMarkRepository;
    private final ScraperConfig scraperConfig;

    @Autowired
    public IndexerCli(HighWaterMarkRepository highWaterMarkRepository, ScraperConfig scraperConfig) {
        this.highWaterMarkRepository = highWaterMarkRepository;
        this.scraperConfig = scraperConfig;
    }

    static void main(String... args) {
        SpringApplication.run(IndexerCli.class, args);
    }

    @Override
    public void run(String @NonNull ... args) {

        log.atInfo()
           .log("{} build {}", IndexerCli.class.toString(), Utility.getApplicationVersion());

        var lockAcquired = new AtomicBoolean(false);

        var commandMain = new CommandParametersMain();
        var commandNew = new CommandParametersNew();
        var commandAll = new CommandParametersAll();
        var commandShow = new CommandParametersShow();
        var commandSettings = new CommandParametersSettings();

        var commander = JCommander.newBuilder()
                                  .addObject(commandMain)
                                  .addCommand(COMMAND_NEW, commandNew)
                                  .addCommand(COMMAND_ALL, commandAll)
                                  .addCommand(COMMAND_SHOW, commandShow)
                                  .addCommand(COMMAND_SETTINGS, commandSettings)
                                  .build();

        try (var file = new RandomAccessFile(LOCK_FILE, "rw");
             var channel = file.getChannel();
             var lock = channel.tryLock()) {

            // Acquire an exclusive lock (blocks until available)
            if (lock == null) {
                throw new LockException("A scraper session is already running");
            }

            lockAcquired.set(true);

            commander.parse(args);

            var command = commander.getParsedCommand();

            if (commandMain.isHelp()) {
                commander.usage();
                System.exit(0);
            }

            if (command == null) {
                log.atError()
                   .log("Command not specified");
                commander.usage();
                System.exit(1);
            }

            if (commandMain.isVerbose()) {
                var rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
                rootLogger.setLevel(Level.TRACE);
            }

            Indexer indexer = switch (command) {
                case COMMAND_ALL -> new IndexAll(commandAll, scraperConfig);
                case COMMAND_NEW -> new IndexNew(commandNew, scraperConfig);
                case COMMAND_SHOW -> new IndexerShow(commandShow, scraperConfig);
                case COMMAND_SETTINGS -> new IndexerSettings(commandSettings, scraperConfig);
                default -> throw new ParameterException("Unknown command");
            };

            indexer.setHighWaterMarkRepository(highWaterMarkRepository);

            if (indexer.isUpdateFunction()) {
                var settings = indexer.getUpdateSettings();
                if (settings.isTestMode()) {
                    indexer.setTestMode();
                }

            }

            var start = Instant.now();
            indexer.execute();
            indexer.shutdown();

            if (indexer.showInfo()) {
                var end = Instant.now();
                var duration = Duration.between(start, end);

                log.atInfo()
                   .log("Index {} finished in {}", command, Utility.formatDuration(duration));
            }
        } catch (ParameterException e) {
            log.atError()
               .log(e.getMessage());
            commander.usage();
            System.exit(1);
        } catch (Exception e) {
            log.atError()
               .log(e.getMessage(), e);
            System.exit(100);
        } finally {
            if (lockAcquired.get() && !LOCK_FILE.delete()) {
                log.atWarn()
                   .log("Failed to delete lock file {}", LOCK_FILE);
            }
        }
    }
}

package com.midrange.scraper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import com.midrange.scraper.model.CommandAll;
import com.midrange.scraper.model.CommandMain;
import com.midrange.scraper.model.CommandNew;
import com.midrange.scraper.model.CommandShow;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.jar.Manifest;

@Slf4j
public class IndexerCli {
    private static final String COMMAND_ALL = "all";
    private static final String COMMAND_NEW = "new";
    private static final String COMMAND_SHOW = "show";

    private static final File LOCK_FILE = new File("indexer.lock");

    static void main(String... args) {

        var applicationVersion = "unknown";

        var cl = IndexerCli.class.getClassLoader();
        try {
            URL url = cl.getResource("META-INF/MANIFEST.MF");
            assert url != null;
            var manifest = new Manifest(url.openStream());
            var version = manifest.getMainAttributes();
            applicationVersion = Optional.ofNullable(version.getValue("Implementation-Version"))
                                         .orElse("not jarred");
        } catch (IOException E) {
            // nothing
        }
        log.atInfo().log("{} build {}", IndexerCli.class.toString(), applicationVersion);

        try (var file = new RandomAccessFile(LOCK_FILE, "rw");
             var channel = file.getChannel();
             var lock = channel.tryLock()) {

            // Acquire an exclusive lock (blocks until available)
            if (lock == null) {
                throw new LockException("A scraper session is already running");
            }

            var commandMain = new CommandMain();
            var commandNew = new CommandNew();
            var commandAll = new CommandAll();
            var commandShow = new CommandShow();

            var commander = JCommander.newBuilder()
                                      .addObject(commandMain)
                                      .addCommand(COMMAND_NEW, commandNew)
                                      .addCommand(COMMAND_ALL, commandAll)
                                      .addCommand(COMMAND_SHOW, commandShow)
                                      .build();
            commander.parse(args);

            var command = commander.getParsedCommand();

            if (commandMain.isHelp()) {
                commander.usage();
                System.exit(0);
            }

            if (command == null) {
                log.atError().log("Command not specified");
                commander.usage();
                System.exit(1);
            }

            if (commandMain.isVerbose()) {
                var rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
                rootLogger.setLevel(Level.TRACE);
            }

            var indexer = switch (command) {
                case COMMAND_ALL -> new IndexAll(commandAll);
                case COMMAND_NEW -> new IndexNew(commandNew);
                case COMMAND_SHOW -> new IndexerShow(commandShow);
                default -> throw new ParameterException("Unknown command");
            };

            if (commandMain.isTestMode()) {
                indexer.setTestMode();
            }

            var start = Instant.now();
            indexer.execute();
            indexer.shutdown();

            if (indexer.showTimings()) {
                var end = Instant.now();
                Duration duration = Duration.between(start, end);

                log.atInfo().log("Index {} finished in {} min, {} seconds", command,
                        duration.toMinutesPart(), duration.toSecondsPart());
            }
        } catch (ParameterException e) {
            log.atError().log(e.getMessage());
            e.getJCommander().usage();
            System.exit(1);
        } catch (Exception e) {
            log.atError().log(e.getMessage(), e);
            System.exit(100);
        } finally {
            if (!LOCK_FILE.delete()) {
                log.atWarn().log("Failed to delete lock file {}", LOCK_FILE);
            }
        }
    }
}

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
import java.util.jar.Attributes;
import java.util.jar.Manifest;

@Slf4j
public class IndexerCli {
    private static final String COMMAND_ALL = "all";
    private static final String COMMAND_NEW = "new";
    private static final String COMMAND_SHOW = "show";

    private static final File LOCK_FILE = new File("indexer.lock");

    static void main(String... args) {

        String applicationVersion = "unknown";

        ClassLoader cl = IndexerCli.class.getClassLoader();
        try {
            URL url = cl.getResource("META-INF/MANIFEST.MF");
            assert url != null;
            Manifest manifest = new Manifest(url.openStream());
            Attributes version = manifest.getMainAttributes();
            applicationVersion = version.getValue("Implementation-Version");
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

            JCommander commander = JCommander.newBuilder()
                                             .addObject(commandMain)
                                             .addCommand(COMMAND_NEW, commandNew)
                                             .addCommand(COMMAND_ALL, commandAll)
                                             .addCommand(COMMAND_SHOW, commandShow)
                                             .build();
            commander.parse(args);

            var command = commander.getParsedCommand();

            if (command == null || commandMain.isHelp()) {
                var builder = new StringBuilder();
                commander.usage(builder);
                log.atError().log(builder.toString());
                System.exit(0);
            }

            if (commandMain.isVerbose()) {
                Logger rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
                rootLogger.setLevel(Level.TRACE);
            }

            var indexer = switch (command) {
                case COMMAND_ALL -> new IndexAll(commandAll);
                case COMMAND_NEW -> new IndexNew(commandNew);
                case COMMAND_SHOW -> new IndexerShow(commandShow);
                default -> throw new ParameterException("Command not specified");
            };

            if (commandMain.isTestMode()) {
                indexer.setTestMode();
            }

            var start = Instant.now();
            indexer.execute();
            indexer.shutdown();
            var end = Instant.now();

            Duration duration = Duration.between(start, end);

            log.atInfo().log("Index {} finished in {} min, {} seconds", command,
                    duration.toMinutesPart(), duration.toSecondsPart());
        } catch (ParameterException e) {
            log.atError().log(e.getMessage());
            var builder = new StringBuilder();
            e.getJCommander().usage(builder);
            log.atError().log(builder.toString());
            System.exit(1);
        } catch (Exception e) {
            log.atError().log(e.getMessage(), e);
            System.exit(100);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            LOCK_FILE.delete();
        }
    }
}

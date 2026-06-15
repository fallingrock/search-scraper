package com.midrange.scraper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.beust.jcommander.IParameterValidator;
import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.ParameterException;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.RandomAccessFile;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Slf4j
public class IndexerCli {
    private static final String COMMAND_ALL = "all";
    private static final String COMMAND_NEW = "new";
    private static final List<String> VALID_COMMANDS = List.of(COMMAND_ALL, COMMAND_NEW);

    @Parameter(description = "Content to scrape (all or new)", required = true, validateWith = ValidFunction.class)
    private String command;

    @Parameter(names = {"--help", "-h"}, help = true)
    private boolean help;

    @Parameter(names = {"--verbose", "-v"}, description = "Enable verbose logging")
    private boolean verbose;

    @Parameter(names = {"--test", "-t"}, description = "Test mode (skip waiting for task completion, compact, & snapshot")
    private boolean testMode;

    @SneakyThrows
    private void execute() {

        if (verbose) {
            Logger rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
            rootLogger.setLevel(Level.TRACE);
        }

        var indexer = switch (command.toLowerCase()) {
            case COMMAND_ALL -> new IndexAll();
            case COMMAND_NEW -> new IndexNew();
            default -> throw new ParameterException("Command not specified");
        };

        if (testMode) {
            indexer.setTestMode();
        }

        var start = Instant.now();
        indexer.execute();
        indexer.shutdown();
        var end = Instant.now();

        Duration duration = Duration.between(start, end);

        log.atInfo().log("Index {} finished in {} min, {} seconds", command,
                duration.toMinutesPart(), duration.toSecondsPart());
    }

    public static class ValidFunction implements IParameterValidator {
        public void validate(String name, String value)
                throws ParameterException {
            if (!VALID_COMMANDS.contains(value)) {
                throw new ParameterException("Function " + value + " invalid");
            }
        }
    }

    private static final File LOCK_FILE = new File("indexer.lock");

    static void main(String... args) {
        try (var file = new RandomAccessFile(LOCK_FILE, "rw");
             var channel = file.getChannel();
             var lock = channel.tryLock()) {

            // Acquire an exclusive lock (blocks until available)
            if (lock == null) {
                throw new LockException("A scraper session is already running");
            }

            var commandLine = new IndexerCli();

            JCommander.newBuilder()
                      .addObject(commandLine)
                      .build()
                      .parse(args);

            commandLine.execute();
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

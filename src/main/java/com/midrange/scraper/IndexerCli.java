package com.midrange.scraper;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.PropertySource;
import org.springframework.shell.core.autoconfigure.CommandRegistryAutoConfiguration;
import org.springframework.shell.core.command.CommandNotFoundException;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.stream.Stream;

@Slf4j
@SpringBootApplication
@PropertySource("classpath:application.properties")
@AutoConfiguration
public class IndexerCli extends CommandRegistryAutoConfiguration {

    private static final File LOCK_FILE = new File("indexer.lock");

    static void main(String @NonNull ... args) {
        var noCommand = (args.length == 0) || Stream.of(args)
                                                    .allMatch(startsWithDoubleDash);

        if (noCommand) {
            log.error("Command not specified");
            args = new String[]{"help"};
        }

        log.info("{} build {}", IndexerCli.class.getSimpleName(), Utility.getApplicationVersion());

        var lockAcquired = new AtomicBoolean(false);

        try (var file = new RandomAccessFile(LOCK_FILE, "rw");
             var channel = file.getChannel();
             var lock = channel.tryLock()) {

            if (lock == null) {
                throw new LockException("A scraper session is already running");
            }

            lockAcquired.set(true);

            SpringApplication.run(IndexerCli.class, args);
        } catch (CommandNotFoundException e) {
            log.error("Command not found");
        } catch (IOException e) {
            log.error("Failed to acquire lock", e);
        } finally {
            if (lockAcquired.get() && !LOCK_FILE.delete()) {
                log.warn("Failed to delete lock file {}", LOCK_FILE);
            }
        }
    }

    private static final Predicate<String> startsWithDoubleDash = p -> p.startsWith("--");

}

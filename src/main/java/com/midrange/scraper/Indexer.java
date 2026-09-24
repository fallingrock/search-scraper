package com.midrange.scraper;

import com.midrange.scraper.data.HighWaterMarkRepository;

/**
 * Represents an indexer interface that defines methods for performing indexing operations.
 * Implementations of this interface are expected to manage the lifecycle of an indexer,
 * including executing indexing tasks, shutting down, setting test modes, and interacting
 * with a high-water mark repository for data tracking.
 */
public interface Indexer {
    void setHighWaterMarkRepository(HighWaterMarkRepository highWaterMarkRepository);

    default boolean showInfo() {
        return true;
    }

    void execute();

    void shutdown();

    void setTestMode();

    String getCommandName();
}

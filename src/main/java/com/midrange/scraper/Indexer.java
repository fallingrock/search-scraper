package com.midrange.scraper;

import com.midrange.scraper.data.HighWaterMarkRepository;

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

package com.midrange.scraper;

public interface Indexer {
    default boolean showInfo() {
        return true;
    }

    void execute();

    void shutdown();

    void setTestMode();
}

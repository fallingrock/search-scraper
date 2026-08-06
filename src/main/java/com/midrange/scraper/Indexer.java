package com.midrange.scraper;

import com.midrange.scraper.data.HighWaterMarkRepository;
import com.midrange.scraper.model.settings.CommandSettingsUpdate;

public interface Indexer {
    void setHighWaterMarkRepository(HighWaterMarkRepository highWaterMarkRepository);

    default boolean showInfo() {
        return true;
    }

    void execute();

    default void shutdown() {
        // nothing
    }

    void setTestMode();

    default boolean isUpdateFunction() {
        return false;
    }

    default CommandSettingsUpdate getUpdateSettings() {
        return null;
    }
}

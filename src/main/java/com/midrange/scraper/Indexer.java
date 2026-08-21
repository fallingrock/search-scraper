package com.midrange.scraper;

import com.midrange.scraper.data.HighWaterMarkRepository;
import com.midrange.scraper.model.settings.CommandParametersUpdate;

public interface Indexer {
    void setHighWaterMarkRepository(HighWaterMarkRepository highWaterMarkRepository);

    default boolean showInfo() {
        return true;
    }

    void execute();

    @SuppressWarnings("EmptyMethod")
    default void shutdown() {
        // nothing
    }

    void setTestMode();

    default boolean isUpdateFunction() {
        return false;
    }

    @SuppressWarnings("SameReturnValue")
    default CommandParametersUpdate getUpdateSettings() {
        return null;
    }
}

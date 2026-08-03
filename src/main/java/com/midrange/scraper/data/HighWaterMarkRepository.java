package com.midrange.scraper.data;

import com.midrange.scraper.model.LastMessageProcessed;
import com.midrange.scraper.model.Page;

import java.util.List;

public interface HighWaterMarkRepository {
    List<LastMessageProcessed> getLastMessagesProcessed();

    LastMessageProcessed getLastMessageProcessed(String list);

    void setLastMessageProcessed(Page page);

    void create();

    void cleanDatabase();
}

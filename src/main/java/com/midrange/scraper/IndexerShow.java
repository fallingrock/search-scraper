package com.midrange.scraper;

import com.midrange.scraper.config.ScraperConfig;
import com.midrange.scraper.model.LastMessageProcessed;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class IndexerShow extends AbstractIndexer {
    @Getter
    private final String commandName = "show";

    public IndexerShow(ScraperConfig scraperConfig) {
        super(scraperConfig);
    }

    private static void logData(LastMessageProcessed l) {
        log.info("{}: month {}, message {}", l.listname(), l.month(), l.messageNumber());
    }

    @Override
    public void execute() {
        getHighWaterMarkRepository().getLastMessagesProcessed()
                                    .forEach(IndexerShow::logData);
    }

    @Override
    public boolean showInfo() {
        return false;
    }
}

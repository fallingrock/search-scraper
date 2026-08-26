package com.midrange.scraper;

import com.midrange.scraper.model.ScraperConfig;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class IndexerShow extends AbstractIndexer {
    @Getter
    private final String commandName = "show";

    public IndexerShow(ScraperConfig scraperConfig) {
        super(scraperConfig);
    }

    @Override
    public void execute() {
        getHighWaterMarkRepository().getLastMessagesProcessed()
                                    .forEach(l -> log.atInfo()
                                                     .log("{}: month {}, message {}",
                                                             l.list(), l.month(), l.messageNumber()));
    }

    @Override
    public boolean showInfo() {
        return false;
    }
}

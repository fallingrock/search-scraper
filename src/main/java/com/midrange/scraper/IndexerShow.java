package com.midrange.scraper;

import com.midrange.scraper.model.ScraperConfig;
import com.midrange.scraper.model.settings.CommandParametersShow;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class IndexerShow extends AbstractIndexer {
    @SuppressWarnings({"unused", "FieldCanBeLocal"})
    private final CommandParametersShow commandParametersShow;

    public IndexerShow(CommandParametersShow commandParametersShow, ScraperConfig scraperConfig) {
        super(scraperConfig);
        this.commandParametersShow = commandParametersShow;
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

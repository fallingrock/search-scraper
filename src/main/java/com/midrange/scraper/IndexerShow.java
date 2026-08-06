package com.midrange.scraper;

import com.midrange.scraper.model.ScraperConfig;
import com.midrange.scraper.model.settings.CommandSettingsShow;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class IndexerShow extends AbstractIndexer {
    @SuppressWarnings({"unused", "FieldCanBeLocal"})
    private final CommandSettingsShow commandSettingsShow;

    public IndexerShow(CommandSettingsShow commandSettingsShow, ScraperConfig scraperConfig) {
        super(scraperConfig);
        this.commandSettingsShow = commandSettingsShow;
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

package com.midrange.scraper;

import com.midrange.scraper.model.CommandShow;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class IndexerShow extends AbstractIndexer {
    @SuppressWarnings({"unused", "FieldCanBeLocal"})
    private final CommandShow commandShow;

    public IndexerShow(CommandShow commandShow) {
        this.commandShow = commandShow;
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

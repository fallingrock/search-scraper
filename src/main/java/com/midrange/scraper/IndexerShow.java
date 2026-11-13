package com.midrange.scraper;

import com.midrange.scraper.config.ScraperConfig;
import com.midrange.scraper.model.LastMessageProcessed;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.stream.Collectors;

@Slf4j
public class IndexerShow extends AbstractIndexer {
    @Getter
    private final String commandName = "show";

    public IndexerShow(ScraperConfig scraperConfig) {
        super(scraperConfig);
    }

    private static String buildListEntry(LastMessageProcessed l) {
        return String.format("%-20s: month %d, message %-5d", l.listname(), l.month(), l.messageNumber());
    }

    @Override
    public void execute() {
        var lastMessageProcessed = getHighWaterMarkRepository().getLastMessagesProcessed();

        String data = lastMessageProcessed.stream()
                                          .map(IndexerShow::buildListEntry)
                                          .collect(Collectors.joining("\n"));

        log.info("Current high water marks:\n{}", data);

    }

    @Override
    public boolean showInfo() {
        return false;
    }
}

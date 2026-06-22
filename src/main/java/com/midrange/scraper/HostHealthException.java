package com.midrange.scraper;

import java.text.MessageFormat;

public class HostHealthException extends ScraperException {
    public HostHealthException(String host) {
        super(MessageFormat.format("Meilisearch instance at {0} is not healthy", host));
    }
}

package com.midrange.scraper;

public abstract class ScraperException extends RuntimeException {
    protected ScraperException(String message) {
        super(message);
    }

    protected ScraperException(Throwable cause) {
        super(cause);
    }

}

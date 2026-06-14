package com.midrange.scraper.model;

public final class Constants {

    private Constants() {
        // nothing
    }

    public static final String MONTH_SENTINEL_FILE = "date.html";
    public static final String LIST_SENTINEL_FILE = "msgcount.json";
    public static final String RSS_FILENAME = "maillist.rss";
    public static final String INDEX_ID = "lists";
    public static final String TEMP_INDEX_ID = "temp_" + INDEX_ID;

    public static final int MAX_FRAGMENTATION = 30;
}

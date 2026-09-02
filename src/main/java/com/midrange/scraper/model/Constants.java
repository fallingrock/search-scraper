package com.midrange.scraper.model;

/**
 * The Constants class provides a collection of static constant values
 * used throughout the application. These constants include configuration
 * values, filenames, and other global settings that remain unchanged.
 * <p>
 * This utility class is not intended to be instantiated and serves
 * as a centralized location for shared static variables.
 */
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

    /**
     * The Fields class provides a set of static constants that represent
     * commonly used field names for accessing and manipulating data across
     * various components of the application.
     * <p>
     * This utility class contains only public static final fields and cannot
     * be instantiated.
     */
    public static final class Fields {
        private Fields() {
            // nothing
        }

        public static final String ID = "id";
        public static final String DATETIME = "datetime";
        public static final String AUTHOR = "author";
        public static final String BODY = "body";
        public static final String LISTNAME = "listname";
        public static final String URL = "url";
        public static final String SUBJECT = "subject";
        public static final String SEQUENCE = "sequence";
        public static final String YEAR = "year";
    }
}

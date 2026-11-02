package com.midrange.scraper.model;

public interface PageSequence {
    long MONTH_MULTIPLIER = 100000L;

    /**
     * Determine absolute sequence of a message using month/year + message number
     *
     * @return sequence of message
     */
    long getSequence();

    /**
     * Retrieve list name
     *
     * @return listname
     */
    String listname();

    /**
     * Calculate absolute sequence of a message using month/year + message number
     *
     * @return sequence of message
     */
    static long calculateSequence(int month, int messageNumber) {
        return (month * MONTH_MULTIPLIER) + messageNumber;
    }
}

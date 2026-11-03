package com.midrange.scraper.model;

import org.jspecify.annotations.NonNull;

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
     * Checks if one page sequence is greater than the other
     *
     * @param pageSequence page sequence to be compared against
     * @return true if the current page sequence is greater than the other page sequence
     */
    default boolean greaterThan(@NonNull PageSequence pageSequence) {
        return this.getSequence() > pageSequence.getSequence();
    }

    /**
     * Calculate absolute sequence of a message using month/year + message number
     *
     * @return sequence of message
     */
    static long calculateSequence(int month, int messageNumber) {
        return (month * MONTH_MULTIPLIER) + messageNumber;
    }
}

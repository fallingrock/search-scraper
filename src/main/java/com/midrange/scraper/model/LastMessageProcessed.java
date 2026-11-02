package com.midrange.scraper.model;

/**
 * Represents the metadata for the last message processed in a mailing list.
 * This record encapsulates the key details necessary to track the state
 * of processing within a specific mailing list.
 * <p>
 * Fields:
 * - `list` (String): The name of the mailing list associated with the processed message.
 * - `month` (int): The numerical representation of the year and month (formatted as YYYYMM)
 * indicating when the message was created.
 * - `messageNumber` (int): The unique identifier for the message within the context
 * of the specified list and month.
 */
public record LastMessageProcessed(String listname, int month, int messageNumber) implements PageSequence {
    public LastMessageProcessed(String list) {
        this(list, 0, 0);
    }

    @Override
    public long getSequence() {
        return PageSequence.calculateSequence(month, messageNumber);
    }
}

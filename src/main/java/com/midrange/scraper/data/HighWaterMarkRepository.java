package com.midrange.scraper.data;

import com.midrange.scraper.model.LastMessageProcessed;
import com.midrange.scraper.model.Page;

import java.util.List;

public interface HighWaterMarkRepository {
    /**
     * Retrieves a list of the last messages processed. Each message is represented
     * by a `LastMessageProcessed` object, which contains the list name, the month,
     * and the message number associated with the last processed message.
     *
     * @return a list of {@code LastMessageProcessed} objects containing information
     * about the last processed messages for different lists.
     */
    List<LastMessageProcessed> getLastMessagesProcessed();

    /**
     * Retrieves the last message processed for the specified list.
     * The result is returned as a {@code LastMessageProcessed} object, which contains
     * the list name, the month, and the message number associated with the last processed message.
     * If no message is found for the given list, a default {@code LastMessageProcessed} object is returned
     * with the list name, a month value of 0, and a message number of 0.
     *
     * @param list the name of the list for which to retrieve the last processed message.
     * @return a {@code LastMessageProcessed} object containing the details of the last processed message
     * for the specified list, or a default object with zeroed values if no message is found.
     */
    LastMessageProcessed getLastMessageProcessed(String list);

    /**
     * Updates the record of the last processed message for the list associated with the specified page.
     * If a record for the list does not already exist, a new record is created. If a record exists,
     * it is updated only if the given page represents a newer message (based on the month and message number).
     *
     * @param page the {@code Page} object containing information about the processed message,
     *             including the list name, month, and message details.
     */
    void setLastMessageProcessed(Page page);

    /**
     * Creates the necessary database table structure for tracking high water mark data.
     * <p>
     * This method drops the existing table schema if it exists and then creates a new table
     * named `SCRAPE_DATA`. The table has the following fields:
     * - `LISTNAME`: The name of the list being tracked, serving as the primary key.
     * - `LAST_MONTH`: An integer representing the last processed month.
     * - `LAST_MESSAGE`: An integer representing the last processed message.
     * - `LAST_UPDATE`: A timestamp indicating the last update time, with a default value
     * of the current timestamp.
     * <p>
     * This operation is typically used to reset or initialize the database state.
     */
    void create();

    /**
     * Removes all data from the database table used for tracking high water mark data.
     * <p>
     * This method truncates the `SCRAPE_DATA` table, effectively clearing its contents
     * while retaining the table structure. It is typically used to reset the database
     * state before importing or processing new data.
     */
    void cleanDatabase();
}

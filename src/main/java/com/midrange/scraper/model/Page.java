package com.midrange.scraper.model;

import org.json.JSONObject;
import org.jspecify.annotations.NonNull;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.regex.Pattern;

import static java.lang.Integer.parseInt;

/**
 * Represents a page with metadata and content, typically retrieved from
 * a web-based source. This record includes details such as the page URL,
 * the subject of the page, its content, author information, and the date
 * and time when the page was created.
 * <p>
 * The `Page` class implements the {@code Comparable<Page>} interface, allowing
 * instances to be sorted based on list name, month, and message number.
 */
public record Page(String url, String subject, String body, String author,
                   LocalDateTime dateTime)
        implements Comparable<Page>, PageSequence {
    private static final Pattern URL_EXP = Pattern.compile("(.+)/(\\d{6})/msg(\\d{5})\\.html");
    private static final int LIST_GROUP = 1;
    private static final int MONTH_GROUP = 2;
    private static final int MSG_NUMBER_GROUP = 3;

    @Override
    public long getSequence() {
        return PageSequence.calculateSequence(month(), messageNumber());
    }

    private String group(int group) {
        var matcher = URL_EXP.matcher(url);
        if (matcher.find()) {
            return matcher.group(group);
        } else {
            return "";
        }
    }

    public int year() {
        return parseInt(group(MONTH_GROUP).substring(0, 4));
    }

    public String listname() {
        return group(LIST_GROUP);
    }

    public int month() {
        return parseInt(group(MONTH_GROUP));
    }

    public long sequence() {
        return Long.parseLong(group(MONTH_GROUP) + group(MSG_NUMBER_GROUP));
    }

    public int messageNumber() {
        return parseInt(group(MSG_NUMBER_GROUP));
    }

    public String key() {
        return String.format("%s_%06d_%05d", listname(), month(), messageNumber());
    }

    public JSONObject toJson() {
        return new JSONObject().put(Fields.ID, key())
                               .put(Fields.SUBJECT, subject())
                               .put(Fields.LISTNAME, listname())
                               .put(Fields.URL, url())
                               .put(Fields.AUTHOR, author())
                               .put(Fields.DATETIME, dateTime())
                               .put(Fields.SEQUENCE, sequence())
                               .put(Fields.YEAR, year())
                               .put(Fields.BODY, body());
    }

    private static final Comparator<Page> PAGE_COMPARATOR = Comparator.comparing(Page::listname)
                                                                      .thenComparing(Page::month)
                                                                      .thenComparing(Page::messageNumber);

    @Override
    public int compareTo(@NonNull Page other) {
        return PAGE_COMPARATOR.compare(this, other);
    }
}

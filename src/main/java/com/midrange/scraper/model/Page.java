package com.midrange.scraper.model;

import lombok.NonNull;
import org.json.JSONObject;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.regex.Pattern;

public record Page(@NonNull String url, @NonNull String subject, @NonNull String body, @NonNull String author,
                   @NonNull LocalDateTime dateTime)
        implements Comparable<Page> {
    private static final Pattern URL_EXP = Pattern.compile("(.+)/(\\d{6})/msg(\\d{5})\\.html");
    private static final int LIST_GROUP = 1;
    private static final int MONTH_GROUP = 2;
    private static final int MSG_NUMBER_GROUP = 3;

    private String group(int group) {
        var matcher = URL_EXP.matcher(url);
        if (matcher.find()) {
            return matcher.group(group);
        } else {
            return "";
        }
    }

    public int year() {
        return Integer.parseInt(group(MONTH_GROUP).substring(0, 4));
    }

    public String listname() {
        return group(LIST_GROUP);
    }

    public int month() {
        return Integer.parseInt(group(MONTH_GROUP));
    }

    public long sequence() {
        return Long.parseLong(group(MONTH_GROUP) + group(MSG_NUMBER_GROUP));
    }

    public int messageNumber() {
        return Integer.parseInt(group(MSG_NUMBER_GROUP));
    }

    public String key() {
        return String.format("%s_%06d_%05d", listname(), month(), messageNumber());
    }

    private static final Comparator<Page> PAGE_COMPARATOR = Comparator.comparing(Page::listname)
                                                                      .thenComparing(Page::month)
                                                                      .thenComparing(Page::messageNumber);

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

    @Override
    public int compareTo(@NonNull Page other) {
        return PAGE_COMPARATOR.compare(this, other);
    }
}

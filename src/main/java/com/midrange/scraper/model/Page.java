package com.midrange.scraper.model;

import lombok.Getter;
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
    private static final Pattern URL_EXP = Pattern.compile("(.+)/((\\d{4})(\\d{2}))/msg(\\d{5})\\.html");

    private enum Group {
        LIST(1),
        YEAR_MONTH(2),
        YEAR(3),
        MONTH(4),
        MSG_NUMBER(5);

        @Getter
        private final int number;

        Group(int number) {
            this.number = number;
        }
    }

    @Override
    public long getSequence() {
        return PageSequence.calculateSequence(yearMonth(), messageNumber());
    }

    private String group(Group group) {
        var matcher = URL_EXP.matcher(url);
        if (matcher.find()) {
            return matcher.group(group.number);
        } else {
            return "";
        }
    }

    public int year() {
        return parseInt(group(Group.YEAR));
    }

    public String listname() {
        return group(Group.LIST);
    }

    @SuppressWarnings("unused")
    public int month() {
        return parseInt(group(Group.MONTH));
    }

    public int yearMonth() { return parseInt(group(Group.YEAR_MONTH)); }

    public long sequence() {
        return Long.parseLong(group(Group.YEAR_MONTH) + group(Group.MSG_NUMBER));
    }

    public int messageNumber() {
        return parseInt(group(Group.MSG_NUMBER));
    }

    public String key() {
        return String.format("%s_%06d_%05d", listname(), yearMonth(), messageNumber());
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

    public boolean bodyNotEmpty() {
        return !body().isBlank();
    }

    private static final Comparator<Page> PAGE_COMPARATOR = Comparator.comparing(Page::listname)
                                                                      .thenComparing(Page::yearMonth)
                                                                      .thenComparing(Page::messageNumber);

    @Override
    public int compareTo(@NonNull Page other) {
        return PAGE_COMPARATOR.compare(this, other);
    }

    public @NonNull String toString() {
        return listname() + "/" + yearMonth() + "/" + messageNumber() + "/" + subject();
    }
}

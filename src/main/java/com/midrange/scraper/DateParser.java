package com.midrange.scraper;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.*;
import java.util.regex.Pattern;

/**
 * A utility class for parsing date strings into LocalDateTime objects using a variety of predefined
 * formats. The class provides thread-safe access through singleton instantiation and maintains
 * a list of custom formatters to handle diverse date patterns.
 */
@Slf4j
public final class DateParser {

    private DateParser() {
        initialize();
    }

    private static DateParser dateParser;

    private boolean badDatesFileChecked;

    public static DateParser getInstance() {
        if (dateParser == null) {
            dateParser = new DateParser();
        }

        return dateParser;
    }

    public static final LocalDateTime INVALID_DATE = LocalDateTime.ofEpochSecond(0, 0, ZoneOffset.UTC);

    @Getter
    private static class Formatter implements Comparable<Formatter> {
        private final DateTimeFormatter formatter;
        private long useCount;

        public Formatter(DateTimeFormatter formatter) {
            this.formatter = formatter.withResolverStyle(ResolverStyle.LENIENT);
        }

        public Formatter(String pattern) {
            this(DateTimeFormatter.ofPattern(pattern, Locale.US));
        }

        public void used() {
            useCount++;
        }

        public String toString() {
            return "%s, used %d times".formatted(formatter.toFormat(), useCount);
        }

        @Override
        public int compareTo(Formatter o) {
            return Long.compare(useCount, o.useCount) * -1;
        }
    }

    private final List<Formatter> formatters = new ArrayList<>();

    private final Map<Pattern, String> tzReplacements = new HashMap<>();

    private static final Path BAD_DATE_FILE = Path.of("bad-dates.txt");

    public static void deleteBadDateFile() {
        log.debug("Deleting bad date file");

        try {
            Files.deleteIfExists(BAD_DATE_FILE);
        } catch (IOException e) {
            log.error("Failed to delete bad date file", e);
        }
    }

    /**
     * Parses a given date string, attempting to match it to various predefined date formats.
     * If a match is found, the string is converted into a {@link LocalDateTime} object.
     * If no match is found, a predefined invalid date constant is returned.
     *
     * @param dateIn the date string to parse; must not be null
     * @return a {@link LocalDateTime} object representing the parsed date if successful,
     * or a predefined invalid date constant if parsing fails
     */
    public LocalDateTime parseDate(String dateIn) {

        var dateToParse = dateIn;
        for (var entry : tzReplacements.entrySet()) {
            dateToParse = entry.getKey().matcher(dateToParse).replaceAll(entry.getValue());
        }

        formatters.sort(Comparator.naturalOrder());

        for (Formatter formatter : formatters) {
            try {
                var zonedDateTime = LocalDateTime.parse(dateToParse, formatter.getFormatter());
                formatter.used();
                return zonedDateTime;
            } catch (DateTimeParseException e) {
                log.trace(e.getMessage());
            }
        }

        logInvalidDate(dateToParse);

        return INVALID_DATE;
    }

    private void logInvalidDate(String dateIn) {

        log.debug("Invalid date format: {}", dateIn);
        try {
            if (!badDatesFileChecked) {
                if (Files.notExists(BAD_DATE_FILE)) {
                    log.info("File {} does not exist, creating", BAD_DATE_FILE);
                    Files.createFile(BAD_DATE_FILE);
                }

                badDatesFileChecked = true;
            }

            Files.writeString(BAD_DATE_FILE, dateIn + '\n', StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.error("Error while writing badDateFile.txt", e);
        }
    }

    public static final String ZONE_SPEC = "[,][ O][ Z][[ ]z][[ ]X][[ ]x]";

    private void initialize() {

        buildTimezoneReplacements();

        buildTimezoneFormatters();
    }

    private void buildTimezoneFormatters() {
        formatters.add(new Formatter(DateTimeFormatter.RFC_1123_DATE_TIME));
        formatters.add(new Formatter(new DateTimeFormatterBuilder()
                                             .optionalStart()
                                             .appendPattern("EEE")
                                             .appendLiteral(", ")
                                             .optionalEnd()
                                             .appendPattern("d MMM ")
                                             .optionalStart()
                                             .appendPattern("yyyy")
                                             .optionalEnd()
                                             .optionalStart()
                                             .appendValueReduced(ChronoField.YEAR, 2, 2, 1900)
                                             .optionalEnd()
                                             .appendLiteral(' ')
                                             .appendPattern("H:mm")
                                             .optionalStart()
                                             .appendLiteral(':')
                                             .appendPattern("ss")
                                             .optionalEnd()
                                             // zone offset
                                             .optionalStart()
                                             .appendLiteral(' ')
                                             .appendPattern("Z")
                                             .optionalEnd()
                                             // zone name, with optional paren
                                             .optionalStart()
                                             .appendLiteral(' ')
                                             .optionalStart()
                                             .appendLiteral('(')
                                             .optionalEnd()
                                             .appendPattern("z")
                                             .optionalStart()
                                             .appendLiteral(')')
                                             .optionalEnd()
                                             .optionalEnd()
                                             .parseDefaulting(ChronoField.OFFSET_SECONDS, 0) // assume UTC if no zone
                                             .toFormatter(Locale.ENGLISH)
        ));

        formatters.add(new Formatter("[EEE ]MMM dd HH:mm:ss yyyy"));
        formatters.add(new Formatter("[EEE[,] ]d MMM yy HH:mm[:ss]" + ZONE_SPEC));
        formatters.add(new Formatter("[EEE[,] ]d MMM yyyy HH:mm[:ss]" + ZONE_SPEC));
        formatters.add(new Formatter("d-MMM-yyyy HH:mm[:ss][,]" + ZONE_SPEC));
        formatters.add(new Formatter("d MMM yy HH:mm[:ss][,]" + ZONE_SPEC));
        formatters.add(new Formatter("d MMM yy HH:mma"));
    }

    private void buildTimezoneReplacements() {
        var tempTzReplacements = new HashMap<String, String>();

        tempTzReplacements.put("ARST", "America/Buenos_Aires");
        tempTzReplacements.put("ART", "America/Argentina/Buenos_Aires");
        tempTzReplacements.put("SMT", "+0400");
        tempTzReplacements.put("SGT", "+0800");
        tempTzReplacements.put("ZE2", "+0200");
        tempTzReplacements.put("BST[+-]\\d+", "+0000");
        tempTzReplacements.put("GST", "+0400");
        tempTzReplacements.put("GDT", "+0100");
        tempTzReplacements.put(" \\(.*\\)|\"|\\+-\\d+|(?:\\+|-)\\d{5,}$", "");
        tempTzReplacements.put("est|EST4EDT|EST\\d", "EST");
        tempTzReplacements.put("GMT\\+", "+");
        tempTzReplacements.put("\\s(?:\\+|-)\\s?\\d{1,3}$", "");
        tempTzReplacements.put("--", "-");
        tempTzReplacements.put(" (\\d{1,2}:\\d{2}) ", " $1:00 ");
        tempTzReplacements.put(" (?:\\+|-)\\d{5,}.+", "");
        tempTzReplacements.put("^[a-zA-Z]+,?\\s?", "");
        tempTzReplacements.put("(\\d{1,2} \\w{3} \\d{4} \\d{1,2}:\\d\\d:\\d\\d) (\\d{4})", "$1 +$2");

        tempTzReplacements.forEach((p, t) -> tzReplacements.put(Pattern.compile(p), t));
    }
}

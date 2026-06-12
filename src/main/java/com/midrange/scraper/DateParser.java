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
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
public class DateParser {

    public static final LocalDateTime INVALID_DATE = LocalDateTime.ofEpochSecond(0, 0, ZoneOffset.UTC);

    @Getter
    private static class Formatter {
        private final DateTimeFormatter formatter;
        private int useCount;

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
            return formatter.toFormat() + ", used " + useCount + " times";
        }
    }

    private static final List<Formatter> formatters = new ArrayList<>();
    private static final Map<String, String> TZ_REPLACEMENTS = new HashMap<>();

    private static final Path BAD_DATE_FILE = Path.of("bad-dates.txt");

    static {
        buildFormatters();

        TZ_REPLACEMENTS.put("ARST", "America/Buenos_Aires");
        TZ_REPLACEMENTS.put("ART", "America/Argentina/Buenos_Aires");
        TZ_REPLACEMENTS.put("SMT", "+0400");
        TZ_REPLACEMENTS.put("SGT", "+0800");
        TZ_REPLACEMENTS.put("ZE2", "+0200");
        TZ_REPLACEMENTS.put("BST[+-]\\d+", "+0000");
        TZ_REPLACEMENTS.put("GST", "+0400");
        TZ_REPLACEMENTS.put("GDT", "+0100");
        TZ_REPLACEMENTS.put(" \\(.*\\)|\"|\\+-\\d+|(?:\\+|-)\\d{5,}$", "");
        TZ_REPLACEMENTS.put("est|EST4EDT|EST\\d", "EST");
        TZ_REPLACEMENTS.put("GMT\\+", "+");
        TZ_REPLACEMENTS.put("\\s(?:\\+|-)\\s?\\d{1,3}$", "");
        TZ_REPLACEMENTS.put("--", "-");
        TZ_REPLACEMENTS.put(" (\\d{1,2}:\\d{2}) ", " $1:00 ");
        TZ_REPLACEMENTS.put(" (?:\\+|-)\\d{5,}.+", "");
        TZ_REPLACEMENTS.put("^[a-zA-Z]+,?\\s?", "");

        try {
            if (Files.exists(BAD_DATE_FILE)) {
                log.info("File {} already exists, deleting", BAD_DATE_FILE);
                Files.delete(BAD_DATE_FILE);
            }

            Files.createFile(BAD_DATE_FILE);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static LocalDateTime parseDate(String dateIn) {

        var dateHolder = new AtomicReference<>(dateIn);

        TZ_REPLACEMENTS.forEach((s, t) -> dateHolder.set(dateHolder.get().replaceAll(s, t).trim()));

        var dateToParse = dateHolder.get();

        formatters.sort(Comparator.comparing(Formatter::getUseCount).reversed());

        for (Formatter formatter : formatters) {
            try {
                var zonedDateTime = LocalDateTime.parse(dateToParse, formatter.getFormatter());
                formatter.used();
                return zonedDateTime;
            } catch (DateTimeParseException e) {
                log.atTrace().log(e.getMessage());
            }
        }

        logInvalidDate(dateToParse);

        return INVALID_DATE;
    }

    private static void logInvalidDate(String dateIn) {

        log.atDebug().log("Invalid date format: {}", dateIn);

        try {
            Files.writeString(BAD_DATE_FILE, dateIn + '\n', StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.atError().log("Error while writing badDateFile.txt", e);
        }
    }

    public static final String ZONE_SPEC = "[,][ O][ Z][[ ]z][[ ]X][[ ]x]";

    private static void buildFormatters() {

        formatters.add(new Formatter(DateTimeFormatter.RFC_1123_DATE_TIME));
        formatters.add(new Formatter(new DateTimeFormatterBuilder()
                .optionalStart().appendPattern("EEE").appendLiteral(", ").optionalEnd()
                .appendPattern("d MMM ")
                .optionalStart().appendPattern("yyyy").optionalEnd()
                .optionalStart().appendValueReduced(ChronoField.YEAR, 2, 2, 1900).optionalEnd()
                .appendLiteral(' ')
                .appendPattern("H:mm")
                .optionalStart().appendLiteral(':').appendPattern("ss").optionalEnd()
                // zone offset
                .optionalStart().appendLiteral(' ').appendPattern("Z").optionalEnd()
                // zone name, with optional paren
                .optionalStart().appendLiteral(' ').optionalStart().appendLiteral('(').optionalEnd().appendPattern("z").optionalStart().appendLiteral(')').optionalEnd().optionalEnd()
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
}

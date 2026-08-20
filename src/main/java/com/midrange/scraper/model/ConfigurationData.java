package com.midrange.scraper.model;

import lombok.Getter;
import net.fallingrock.msutil.SynonymUtils;

import java.text.MessageFormat;
import java.util.*;
import java.util.stream.IntStream;

import static net.fallingrock.msutil.SynonymUtils.synonymGenerator;

public final class ConfigurationData {
    @Getter
    private final Map<String, String[]> synonyms = new TreeMap<>();

    private static final List<String> RELEASE_FORMATS = List.of("{0}.{1}", "V{0}R{1}");
    private static final List<String> S3X_FORMATS = List.of("S/{0}", "System/{0}", "Sys/{0}", "S{0}");
    private static final List<String> ARCH_FORMATS = List.of("{0}bit", "{0} bit", "{0}-bit");

    private static final List<String> IBMI_NAMES = List.of("IBM i", "IBMi", "AS/400", "AS400", "System i", "Systemi", "iSeries");

    public ConfigurationData() {
        populateConfiguration();
    }

    private Map<String, String[]> synonymFormatter(List<String> formats, Object... values) {

        Map<String, String[]> mappedValues = new TreeMap<>();

        Arrays.stream(values)
              .map(value -> listFormater(formats, value))
              .map(SynonymUtils::synonymGenerator)
              .forEach(mappedValues::putAll);

        return mappedValues;
    }

    private void populateConfiguration() {

        synonyms.putAll(synonymGenerator(IBMI_NAMES));
        synonyms.putAll(synonymFormatter(S3X_FORMATS, 34, 36, 38));
        synonyms.putAll(synonymFormatter(ARCH_FORMATS, 32, 48, 64));

        var releases = new TreeMap<String, String[]>();
        releases.putAll(releaseGenerator(1, 1, 3));
        releases.putAll(releaseGenerator(2, 1, 3));
        releases.putAll(releaseGenerator(3, 1, 2));
        releases.putAll(releaseGenerator(3, 6, 7));
        releases.putAll(releaseGenerator(4, 1, 5));
        releases.putAll(releaseGenerator(5, 1, 4));
        releases.putAll(releaseGenerator(6, 1));
        releases.putAll(releaseGenerator(7, 1, 6));

        synonyms.putAll(releases);

        dictionaryList.addAll(synonyms.keySet());
        dictionary = dictionaryList.toArray(new String[0]);
    }

    @Getter
    private final String[] disableOnAttributes = {Fields.DATETIME, Fields.LISTNAME, Fields.URL, Fields.ID};

    @Getter
    private String[] dictionary;

    @Getter
    final private String[] nonSeparatorTokens = {
            "%",
            "/",
            "$",
            "#",
            "+",
            "*",
            "&",
            "(",
            ")",
            "-"
    };

    private final List<String> dictionaryList = new ArrayList<>(List.of(
            "C++",
            "C#",
            "QSYS2",
            "DB2",
            "PUB400"
    ));

    @Getter
    private final String[] searchableAttributes = {Fields.BODY, Fields.SUBJECT};

    @Getter
    private final String[] sortableAttributes = {Fields.DATETIME, Fields.SEQUENCE};

    @Getter
    private final String[] filterableAttributes = {Fields.LISTNAME, Fields.ID, Fields.YEAR};

    @Getter
    private final String distinctAttributes = Fields.ID;

    @Getter
    private final String[] stopWords = {
            "[EXTERNAL]",
            "EXTERNAL:",
            "FWD:",
            "RE:",
            "a",
            "an",
            "and",
            "are",
            "as",
            "at",
            "be",
            "but",
            "by",
            "for",
            "if",
            "in",
            "into",
            "is",
            "it",
            "no",
            "not",
            "of",
            "on",
            "or",
            "such",
            "that",
            "the",
            "their",
            "then",
            "there",
            "these",
            "they",
            "this",
            "to",
            "was",
            "will",
            "with",
            "unsub",
            "unsubscribe",
            "majordomo",
            "mailman",
            "midrange.com"
    };

    private static Map<String, String[]> releaseGenerator(int major, int minor) {
        var releaseNames = listFormater(RELEASE_FORMATS, major, minor);
        return synonymGenerator(releaseNames);
    }

    private static List<String> listFormater(List<String> formats, Object... values) {
        return formats.stream()
                      .map(format -> MessageFormat.format(format, values))
                      .toList();
    }

    private static Map<String, String[]> releaseGenerator(int major, int minorFrom, int minorTo) {
        var releases = new HashMap<String, String[]>();
        IntStream.rangeClosed(minorFrom, minorTo)
                 .mapToObj(minor -> releaseGenerator(major, minor))
                 .forEach(releases::putAll);

        return releases;
    }
}

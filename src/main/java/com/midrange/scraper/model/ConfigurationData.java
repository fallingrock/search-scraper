package com.midrange.scraper.model;

import lombok.Getter;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public final class ConfigurationData {
    @Getter
    private final Map<String, String[]> synonyms = new HashMap<>();

    private static final List<String> RELEASE_FORMATS = List.of("{0}.{1}", "V{0}R{1}");
    private static final List<String> SYSTEM_FORMATS = List.of("S/{0}", "System/{0}", "Sys/{0}", "S{0}");

    private static final List<String> IBMI_NAMES = List.of("IBM i", "IBMi", "AS/400", "AS400", "System i", "Systemi", "iSeries");
    private static final List<String> S36_NAMES = systemGenerator(36);
    private static final List<String> S38_NAMES = systemGenerator(38);
    private static final List<String> S34_NAMES = systemGenerator(34);
    private static final List<String> ARCH_64_NAMES = List.of("64bit", "64 bit");
    private static final List<String> ARCH_32_NAMES = List.of("32bit", "32 bit");

    public ConfigurationData() {
        populateConfiguration();
    }

    private void populateConfiguration() {

        synonyms.putAll(synonymGenerator(IBMI_NAMES));
        synonyms.putAll(synonymGenerator(S36_NAMES));
        synonyms.putAll(synonymGenerator(S38_NAMES));
        synonyms.putAll(synonymGenerator(S34_NAMES));
        synonyms.putAll(synonymGenerator(ARCH_64_NAMES));
        synonyms.putAll(synonymGenerator(ARCH_32_NAMES));

        var releases = new HashMap<String, String[]>();
        releases.putAll(releaseGenerator(1, 1, 3));
        releases.putAll(releaseGenerator(2, 1, 3));
        releases.putAll(releaseGenerator(3, 1, 2));
        releases.putAll(releaseGenerator(3, 6, 7));
        releases.putAll(releaseGenerator(4, 1, 5));
        releases.putAll(releaseGenerator(5, 1, 4));
        releases.putAll(releaseGenerator(6, 1));
        releases.putAll(releaseGenerator(7, 1, 6));

        synonyms.putAll(releases);

        dictionaryList.addAll(releases.keySet());
        dictionaryList.addAll(S34_NAMES);
        dictionaryList.addAll(S36_NAMES);
        dictionaryList.addAll(S38_NAMES);
        dictionary = dictionaryList.toArray(new String[0]);
    }

    @Getter
    private final String[] disableOnAttributes = {Fields.DATETIME, Fields.LISTNAME, Fields.URL, Fields.ID};

    @Getter
    private String[] dictionary;

    @Getter
    final private String[] nonSeperatorTokens = {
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
        var releaseNames = RELEASE_FORMATS.stream()
                                          .map(format -> MessageFormat.format(format, major, minor))
                                          .toList();
        return synonymGenerator(releaseNames);
    }

    private static List<String> systemGenerator(int model) {
        return SYSTEM_FORMATS.stream()
                             .map(format -> MessageFormat.format(format, model))
                             .toList();
    }

    private static Map<String, String[]> releaseGenerator(int major, int minorFrom, int minorTo) {
        var releases = new HashMap<String, String[]>();
        IntStream.rangeClosed(minorFrom, minorTo)
                 .mapToObj(minor -> releaseGenerator(major, minor))
                 .forEach(releases::putAll);

        return releases;
    }

    private static Map<String, String[]> synonymGenerator(List<String> names) {
        return names.stream()
                    .collect(Collectors.toMap(
                            Function.identity(),
                            key -> names.stream()
                                        .filter(value -> !key.equals(value))
                                        .toArray(String[]::new)
                    ));
    }
}

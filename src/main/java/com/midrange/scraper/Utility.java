package com.midrange.scraper;

import java.net.URL;
import java.text.MessageFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public final class Utility {
    private Utility() {
        // nothing
    }

    public static String formatDuration(Instant time) {
        var duration = Duration.between(time, Instant.now());
        return MessageFormat.format("{0} minutes, {1}.{2} seconds",
                duration.toMinutesPart(), duration.toSecondsPart(), duration.toMillisPart());
    }

    public static URL getResourceUrl(String resourceName) {
        return Objects.requireNonNull(IndexerCli.class.getClassLoader().getResource(resourceName));
    }

    public static String buildMultipleRegex(String first, String second, String... thirdAndMore) {
        List<String> regexes = new ArrayList<>(thirdAndMore.length + 2);
        regexes.add(first);
        regexes.add(second);

        if (thirdAndMore.length > 0) {
            regexes.addAll(Arrays.asList(thirdAndMore));
        }

        return regexes.stream()
                      .collect(Collectors.joining("|", "(", ")"));

    }
}

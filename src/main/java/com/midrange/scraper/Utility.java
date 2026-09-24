package com.midrange.scraper;

import lombok.extern.slf4j.Slf4j;

import java.net.URL;
import java.text.MessageFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

@Slf4j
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
}

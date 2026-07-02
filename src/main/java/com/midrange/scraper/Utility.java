package com.midrange.scraper;

import java.io.IOException;
import java.net.URL;
import java.text.MessageFormat;
import java.time.Duration;
import java.util.Optional;
import java.util.jar.Manifest;

public final class Utility {
    private Utility() {
        // nothing
    }

    public static String formatDuration(Duration duration) {
        return MessageFormat.format("{0} minutes, {1}.{2} seconds",
                duration.toMinutesPart(), duration.toSecondsPart(), duration.toMillisPart());

    }

    public static String getApplicationVersion() {
        String applicationVersion = null;

        var cl = IndexerCli.class.getClassLoader();
        try {
            URL url = cl.getResource("META-INF/MANIFEST.MF");
            assert url != null;
            var manifest = new Manifest(url.openStream());
            var version = manifest.getMainAttributes();
            applicationVersion = Optional.ofNullable(version.getValue("Implementation-Version"))
                                         .orElse("not jarred");
        } catch (IOException E) {
            // nothing
        }

        return Optional.ofNullable(applicationVersion)
                       .orElse("<unknown>");
    }
}

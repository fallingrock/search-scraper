package com.midrange.scraper.model;

import com.midrange.scraper.ConfigurationException;
import com.midrange.scraper.Utility;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.fallingrock.msutil.SynonymUtils;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static net.fallingrock.msutil.SynonymUtils.synonymGenerator;

@Slf4j
public final class ConfigurationData {
    private static final String DICTIONARY_TXT = "dictionary.txt";
    private static final String CONFIG_FOLDER = "configData";
    private static final String NON_SEPARATOR_TOKENS_TXT = "nonSeparatorTokens.txt";

    @Getter
    private final Map<String, String[]> synonyms = new TreeMap<>();

    private static final List<String> RELEASE_FORMATS = List.of("{0}.{1}", "V{0}R{1}");
    private static final List<String> S3X_FORMATS = List.of("S/{0}", "System/{0}", "Sys/{0}", "S{0}");
    private static final List<String> ARCH_FORMATS = List.of("{0}bit", "{0} bit", "{0}-bit");

    private static final List<String> IBMI_NAMES = List.of("IBM i", "IBMi", "AS/400", "AS400", "System i", "Systemi",
                                                           "iSeries");

    public ConfigurationData() {
        populateConfiguration();
    }

    private static Map<String, String[]> synonymFormatter(List<String> formats, Object... values) {

        var mappedValues = new TreeMap<String, String[]>();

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

        loadDictionary();
        loadNonSeparatorTokens();
    }

    @Getter
    private final String[] disableOnAttributes = {Fields.DATETIME, Fields.LISTNAME, Fields.URL, Fields.ID};

    @Getter
    private String[] dictionary = {};

    @Getter
    private String[] nonSeparatorTokens = {};

    @Getter
    private final String[] searchableAttributes = {Fields.BODY, Fields.SUBJECT};

    @Getter
    private final String[] sortableAttributes = {Fields.DATETIME, Fields.SEQUENCE};

    @Getter
    private final String[] filterableAttributes = {Fields.LISTNAME, Fields.ID, Fields.YEAR};

    @Getter
    private final String distinctAttributes = Fields.ID;

    private static final String STOPWORD_FOLDER = "stopwords";

    private void loadNonSeparatorTokens() {
        var nonSeparatorTokenData = loadResourceToList(NON_SEPARATOR_TOKENS_TXT);

        nonSeparatorTokens = nonSeparatorTokenData.toArray(new String[0]);
    }

    private @NonNull List<String> loadResourceToList(String filename) {
        var listData = new ArrayList<String>();

        try {
            getTextFromFile(getResourcePath(CONFIG_FOLDER).resolve(filename))
                    .distinct()
                    .forEach(listData::add);
        } catch (URISyntaxException | IOException e) {
            log.warn("Failed to load {}", filename, e);
        }

        return listData;
    }

    private void loadDictionary() {
        var dictionaryList = loadResourceToList(DICTIONARY_TXT);

        dictionaryList.addAll(synonyms.keySet());
        dictionary = dictionaryList.toArray(new String[0]);
    }

    private static final Predicate<String> IS_NOT_EMPTY = w -> !w.isEmpty();

    public String[] getStopWords() {
        var stopwords = new LinkedHashSet<String>();

        // Look up the directory via the class loader
        try {
            var stopwordPath = getResourcePath(STOPWORD_FOLDER);

            log.debug("Loading stopword files from {}", stopwordPath);

            // Stream through the paths to extract file names or process contents
            try (var walk = Files.walk(stopwordPath, 1)) {
                walk.filter(Files::isRegularFile)
                    .filter(IS_TEXT_FILE)
                    .flatMap(ConfigurationData::getTextFromFile)
                    .filter(IS_NOT_EMPTY)
                    .sorted()
                    .forEach(stopwords::add);
            }
        } catch (URISyntaxException | IOException e) {
            throw new ConfigurationException(e);
        }

        return stopwords.toArray(String[]::new);
    }

    private @NonNull Path getResourcePath(String folder) throws URISyntaxException, IOException {
        var uri = Utility.getResourceUrl(folder)
                         .toURI();
        Path stopwordPath;

        // Handle cases where the resource folder is packed inside a JAR file
        if ("jar".equals(uri.getScheme())) {
            try (FileSystem fileSystem = FileSystems.newFileSystem(uri, Collections.emptyMap())) {
                stopwordPath = fileSystem.getPath(folder);
            }
        } else {
            stopwordPath = Paths.get(uri);
        }
        return stopwordPath;
    }

    private static final Predicate<Path> IS_TEXT_FILE = path -> path.toString()
                                                                    .endsWith(".txt");

    private static Stream<String> getTextFromFile(@NonNull Path path) {
        try {
            log.debug("Loading text from {}", path.getFileName());
            return Files.readAllLines(path)
                        .stream()
                        .map(String::strip); // remove whitespace
        } catch (IOException e) {
            log.error("Unable to load {}", path, e);
            return Stream.empty();
        }
    }

    private static List<String> listFormater(List<String> formats, Object... values) {
        return formats.stream()
                      .map(format -> MessageFormat.format(format, values))
                      .toList();
    }

    private static Map<String, String[]> releaseGenerator(int major, int minor) {
        var releaseNames = listFormater(RELEASE_FORMATS, major, minor);
        return synonymGenerator(releaseNames);
    }

    /**
     * Generates a mapping of release identifiers to arrays of related release details
     * based on the specified major version and a range of minor versions.
     * This method combines data from multiple calls to a sub-method that handles
     * individual minor versions.
     *
     * @param major     the major version number for the releases
     * @param minorFrom the starting minor version (inclusive)
     * @param minorTo   the ending minor version (inclusive)
     * @return a map where the keys are release identifiers and the values
     * are arrays of related release details
     */
    private static Map<String, String[]> releaseGenerator(int major, int minorFrom, int minorTo) {
        var releases = new HashMap<String, String[]>();
        IntStream.rangeClosed(minorFrom, minorTo)
                 .mapToObj(minor -> releaseGenerator(major, minor))
                 .forEach(releases::putAll);

        return releases;
    }
}

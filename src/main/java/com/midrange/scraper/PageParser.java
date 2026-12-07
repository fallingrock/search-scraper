package com.midrange.scraper;

import com.midrange.scraper.model.Page;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class PageParser {

    private final Path basePath;

    private static final Pattern HEADERS_PATTERN = Pattern.compile(Utility.buildMultipleRegex("from", "date"),
                                                                   Pattern.CASE_INSENSITIVE);

    private static String[] splitListItem(String h) {
        return h.split(":", 2);
    }

    /**
     * Parses the content of a file located at the provided path and extracts structured information
     * to construct a {@code Page} object. The method processes the file to obtain the subject, headers,
     * author, date, and body content.
     *
     * @param path the relative path to the file to be parsed, resolved against the basePath
     * @return a {@code Page} object containing the structured data extracted from the parsed file
     */
    public Page parse(Path path) {
        var filePath = basePath.resolve(path);

        try {
            var document = Jsoup.parse(filePath.toFile());

            var subject = extractSubject(document);

            var headers = extractHeaders(document);

            var fromName = sanitizeAuthor(headers.get("from"));
            var msgDate = parseDate(headers.get("date"));

            var url = basePath.relativize(filePath)
                              .toString();

            var body = extractBody(document);

            return new Page(url, subject, body, fromName, msgDate);
        } catch (IOException e) {
            throw new IndexingException(e);
        }
    }

    private static String extractSubject(Document document) {
        return document.select("h1#msgsubject")
                       .text();
    }

    private static final String TEXT_REMOVE = Utility.buildMultipleRegex(
            "\\s\\s", // double space
            "\\n", // new line
            "(at|on) (a )? message dated .* (wrote|write):", // quote header
            "(?:>\\s+){2,}", // more than three quote // indents
            "(\\+\\-{3})\\s\\|.+\\1",// old style footer
            "@\\S+\\.\\w{2,}\\s", // email address
            "\\s_{2,}\\s", // multiple underscores
            "\\+(\\s\\|){3,5}\\s\\+"); // stripped footer remenants

    private static final Pattern TEXT_REMOVE_PATTERN = Pattern.compile(TEXT_REMOVE,
                                                                       Pattern.CASE_INSENSITIVE | Pattern.MULTILINE | Pattern.DOTALL);

    private static final List<String> HTML_TAGS_TO_REMOVE = List.of("a", "blockquote", "br", "i");

    private static final Safelist SAFELIST = Safelist.relaxed()
                                                     .addAttributes("div", "id");

    private static final Cleaner DOC_CLEANER = new Cleaner(SAFELIST);

    /**
     * Extracts the body content from the provided HTML {@code Document}. This method
     * selects the content within the element with the ID "msgbody", removes any
     * {@code blockquote} elements within it, and then sanitizes the extracted text
     * by applying a regex transformation and replacing newline characters with spaces.
     *
     * @param document the {@code Document} object representing the HTML structure
     *                 from which the body content will be extracted
     * @return the sanitized and processed body content as a {@code String}
     */
    @NotNull
    private static String extractBody(Document document) {
        var bodyDoc = DOC_CLEANER.clean(document)
                                 .select("#msgbody");

        // remove all unneeded html tags
        HTML_TAGS_TO_REMOVE.stream()
                           .map(bodyDoc::select)
                           .forEach(Elements::remove);

        return TEXT_REMOVE_PATTERN.matcher(bodyDoc.text())
                                  .replaceAll(" ")
                                  .strip();
    }

    private static Map<String, String> extractHeaders(Document document) {
        return document.select("table#header-table ul li")
                       .stream()
                       .map(Element::text)
                       .map(PageParser::splitListItem)
                       .filter(headerMatches)
                       .collect(Collectors.toMap(
                               h -> h[0].toLowerCase(),
                               h -> h[1].trim(),
                               (oldValue, _) -> oldValue)
                       );
    }

    private static final Predicate<String[]> headerMatches = h ->
            HEADERS_PATTERN.matcher(h[0])
                           .matches();

    private static final Pattern AUTHOR_EXP = Pattern.compile(Utility.buildMultipleRegex("<.*>", "\""));

    private static String sanitizeAuthor(String originalAuthor) {
        // first try to get the author name by removing an email address in lt/gt.
        // also remove quotes
        var author = AUTHOR_EXP.matcher(originalAuthor)
                               .replaceAll("")
                               .trim();

        // if the author is empty, grab the first part of the email address
        if (author.isEmpty() || author.equals(originalAuthor)) {
            author = originalAuthor.split("@")[0];
        }

        return author;
    }

    private static final Pattern MSG_EXP = Pattern.compile("msg\\d{5}\\.html");

    public static final Predicate<Path> isMessageFile = f ->
            MSG_EXP.matcher(f.getFileName()
                             .toString())
                   .matches();


    private static LocalDateTime parseDate(String date) {
        return DateParser.getInstance()
                         .parseDate(date);
    }
}

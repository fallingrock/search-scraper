package com.midrange.scraper;

import com.midrange.scraper.model.Page;
import lombok.SneakyThrows;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class PageParser {

    private final Path basePath;
    private final int basePathLength;

    private static final Pattern HEADERS_PATTERN = Pattern.compile("from|date",
            Pattern.CASE_INSENSITIVE);

    public PageParser(Path basePath) {
        this.basePath = basePath;
        basePathLength = basePath.toString().length() + 1;
    }

    @SneakyThrows
    public Page parse(Path path) {
        var filePath = basePath.resolve(path);

        var document = Jsoup.parse(filePath.toFile());

        var subject = document.select("h1#msgsubject")
                              .text();

        var headers = document.select("table#header-table ul li")
                              .stream()
                              .map(Element::text)
                              .map(h -> h.split(":", 2))
                              .filter(h -> HEADERS_PATTERN.matcher(h[0]).matches())
                              .collect(Collectors.toMap(
                                      h -> h[0].toLowerCase(),
                                      h -> h[1].trim(),
                                      (oldValue, _) -> oldValue)
                              );

        var fromName = sanatizeAuthor(headers.get("from"));
        var msgDate = parseDate(headers.get("date"));

        var url = filePath.toString()
                          .substring(basePathLength);

        var bodyDoc = document.select("#msgbody");
        bodyDoc.select("blockquote")
               .remove();
        var body = cleanup(bodyDoc.text());

        return new Page(url, subject, body, fromName, msgDate);
    }

    private static final Pattern AUTHOR_EXP = Pattern.compile("<.*>|\"");

    private String sanatizeAuthor(String originalAuthor) {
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

    public static boolean isMessageFile(Path f) {
        var m = MSG_EXP.matcher(f.getFileName().toString());
        return m.find();
    }

    private static final Pattern MHONARC_EXP = Pattern.compile("<!--X-.+-->");

    private static String cleanup(String body) {
        return MHONARC_EXP.matcher(body)
                          .replaceAll("")
                          .replace('\n', ' ');
    }

    private static LocalDateTime parseDate(String date) {
        return DateParser.getInstance()
                         .parseDate(date);
    }
}

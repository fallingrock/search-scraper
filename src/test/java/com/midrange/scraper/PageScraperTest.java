package com.midrange.scraper;

import com.midrange.scraper.model.Page;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static com.midrange.scraper.PageParser.isMessageFile;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PageScraperTest {

    private static PageParser pageParser;

    private static final Path BASE_DIR = Path.of("/Users/david/archives/html");

    @BeforeAll
    static void setup() {
        pageParser = new PageParser(BASE_DIR);
    }

    @Test
    @DisplayName("basicParse")
    void testBasicParse() {
        var pathName = "midrange-l/202601/msg00001.html";

        var filePath = BASE_DIR.resolve(pathName);

        AtomicReference<Page> pageHolder = new AtomicReference<>();

        assertDoesNotThrow(() -> pageHolder.set(pageParser.parse(filePath)));

        var page = pageHolder.get();

        assertEquals("midrange-l", page.listname());
        assertEquals(202601, page.yearMonth());
        assertEquals(pathName, page.url());
        assertEquals("midrange-l_202601_00001", page.key());

    }

    @Test
    @DisplayName("testMultiple")
    void testMultiple() {
        var directory = BASE_DIR.resolve("midrange-l/202601");

        AtomicReference<Page> pageHolder = new AtomicReference<>();

        try (var files = Files.list(directory)) {

            files.filter(isMessageFile)
                 .forEach(path -> {
                     assertDoesNotThrow(() -> pageHolder.set(pageParser.parse(path)));

                     var page = pageHolder.get();

                     assertEquals("midrange-l", page.listname());
                     assertEquals(202601, page.yearMonth());
                 });
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}

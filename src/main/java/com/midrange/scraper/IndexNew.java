package com.midrange.scraper;

import com.midrange.scraper.model.CommandNew;
import com.midrange.scraper.model.Constants;
import com.midrange.scraper.model.Page;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class IndexNew extends Indexer {

    private final AtomicInteger pageCount = new AtomicInteger(0);

    private final CommandNew commandNew;

    public IndexNew(CommandNew commandNew) {
        this.commandNew = commandNew;
    }

    @Override
    @SneakyThrows
    public void execute() {
        if (commandNew.isClean()) {
            getPersistenceManager().cleanDatabase();
        }

        try (var paths = Files.list(getRootDir())) {
            paths.filter(this::isIndexable)
                 .forEach(this::processList);
        }

        if (pageCount.get() > 0) {
            compactIndex();
        }
    }

    @SneakyThrows
    private void processList(Path path) {
        var rssFile = path.resolve(Constants.RSS_FILENAME);
        if (Files.exists(rssFile)) {
            var input = new SyndFeedInput();
            var feed = input.build(new XmlReader(rssFile.toFile()));
            var pages = feed.getEntries()
                            .stream()
                            .map(this::processRssEntry)
                            .sorted(Comparator.comparing(Page::messageNumber))
                            .filter(this::pageNotIndexed)
                            .toList();

            if (!pages.isEmpty()) {
                log.atInfo().log("Indexing {} pages from {}", pages.size(), path);
                pageCount.addAndGet(pages.size());
                indexPages(pages);
            } else {
                log.atInfo().log("No pages in {} to index", path);
            }
        }
    }

    private boolean pageNotIndexed(Page page) {
        var lastPage = getPersistenceManager().getLastMessageProcessed(page.listname());

        return !(page.month() < lastPage.month() || page.messageNumber() <= lastPage.messageNumber());
    }

    private Page processRssEntry(SyndEntry l) {
        var link = l.getLink();
        var relativePath = link.substring(getBaseUrl().length() + 1);
        var pagePath = getRootDir().resolve(relativePath);
        return getPageParser().parse(pagePath);
    }
}

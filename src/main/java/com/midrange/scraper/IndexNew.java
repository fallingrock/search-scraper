package com.midrange.scraper;

import com.midrange.scraper.model.CommandNew;
import com.midrange.scraper.model.Constants;
import com.midrange.scraper.model.Page;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.FeedException;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class IndexNew extends AbstractIndexer {

    private final AtomicInteger pageCount = new AtomicInteger(0);

    private final CommandNew commandNew;

//    private final PersistenceManager persistenceManager = getPersistenceManager();

    private final PageParser pageParser = getPageParser();

    public IndexNew(CommandNew commandNew) {
        this.commandNew = commandNew;
    }

    @Override
//    @SneakyThrows
    public void execute() {
        if (commandNew.isClean()) {
            getHighWaterMarkRepository().cleanDatabase();
        }

        try (var paths = Files.list(getRootDir())) {
            paths.filter(this::isIndexable)
                 .sorted(DIRECTORY_COMPARATOR)
                 .forEach(this::processList);
        } catch (IOException e) {
            throw new IndexingException(e);
        }

        if (pageCount.get() > 0) {
            compactIndex();
        }
    }

    //    @SneakyThrows
    private void processList(Path path) {
        var rssFile = path.resolve(Constants.RSS_FILENAME);
        if (Files.exists(rssFile)) {
            var input = new SyndFeedInput();
            SyndFeed feed;
            try {
                feed = input.build(new XmlReader(rssFile.toFile()));
            } catch (FeedException | IOException e) {
                throw new IndexingException(e);
            }

            var pages = feed.getEntries()
                            .stream()
                            .map(this::processRssEntry)
                            .filter(excludePage)
                            .sorted(Comparator.comparing(Page::messageNumber))
                            .filter(this::pageNotIndexed)
                            .toList();

            if (pages.isEmpty()) {
                log.atInfo()
                   .log("No pages to index in {}", path);
                return;
            }

            var pagesCount = pages.size();
            log.atInfo()
               .log("Indexing {} pages from {}", pagesCount, path);
            pageCount.addAndGet(pagesCount);
            indexPages(pages);
        }
    }

    private boolean pageNotIndexed(Page page) {
        var lastPage = getHighWaterMarkRepository().getLastMessageProcessed(page.listname());

        return !(page.month() < lastPage.month() || page.messageNumber() <= lastPage.messageNumber());
    }

    private Page processRssEntry(SyndEntry l) {
        var link = l.getLink();
        var relativePath = link.substring(getBaseUrl().length() + 1);
        var pagePath = getRootDir().resolve(relativePath);
        return pageParser.parse(pagePath);
    }
}

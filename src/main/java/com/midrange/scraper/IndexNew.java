package com.midrange.scraper;

import com.midrange.scraper.model.Constants;
import com.midrange.scraper.model.Page;
import com.midrange.scraper.model.ScraperConfig;
import com.midrange.scraper.model.settings.CommandParametersNew;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.FeedException;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class IndexNew extends AbstractIndexer {

    private final AtomicInteger pageCount = new AtomicInteger(0);

    @Getter
    private final CommandParametersNew updateSettings;

    private final PageParser pageParser = getPageParser();

    public IndexNew(CommandParametersNew updateSettings, ScraperConfig scraperConfig) {
        super(scraperConfig);
        this.updateSettings = updateSettings;
    }

    @Override
    public boolean isUpdateFunction() {
        return true;
    }

    @Override
    public void execute() {
        if (updateSettings.isClean()) {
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

    private void processList(Path path) {
        var rssFile = path.resolve(Constants.RSS_FILENAME);

        if (Files.notExists(rssFile)) {
            log.atDebug()
               .log("No RSS file found in {}", path);
            return;
        }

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
                        .filter(includePage)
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

    private boolean pageNotIndexed(Page page) {
        var lastPage = getHighWaterMarkRepository().getLastMessageProcessed(page.listname());

        return !(page.month() < lastPage.month() || page.messageNumber() <= lastPage.messageNumber());
    }

    private Page processRssEntry(SyndEntry entry) {
        var link = entry.getLink();
        var relativePath = link.substring(getBaseUrl().length() + 1);
        var pagePath = getRootDir().resolve(relativePath);
        return pageParser.parse(pagePath);
    }
}

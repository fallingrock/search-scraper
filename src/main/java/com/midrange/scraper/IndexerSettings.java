package com.midrange.scraper;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.meilisearch.sdk.model.Settings;
import com.midrange.scraper.config.ScraperConfig;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class IndexerSettings extends AbstractIndexer {

    @Getter
    private final String commandName = "settings";

    public IndexerSettings(ScraperConfig scraperConfig) {
        super(scraperConfig);
    }

    @Override
    public void execute() {

        var index = getIndex();

        var settings = index.getSettings();

        var mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

        mapper.addMixIn(Settings.class, MixIn.class);

        var writer = mapper.writerWithDefaultPrettyPrinter();

        try {
            var prettyJson = writer.writeValueAsString(settings);
            log.info("Settings for {}:\n{}", index.getUid(), prettyJson);
        } catch (JsonProcessingException e) {
            throw new IndexingException(e);
        }

    }

    abstract static class MixIn {
        @JsonIgnore
        abstract String[] getFilterableAttributes();
    }

    @Override
    public boolean showInfo() {
        return false;
    }
}

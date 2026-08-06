package com.midrange.scraper;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.meilisearch.sdk.model.Settings;
import com.midrange.scraper.model.ScraperConfig;
import com.midrange.scraper.model.settings.CommandParametersSettings;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class IndexerSettings extends AbstractIndexer {

    @SuppressWarnings({"unused", "FieldCanBeLocal"})
    private final CommandParametersSettings commandParametersSettings;

    public IndexerSettings(CommandParametersSettings commandParametersSettings, ScraperConfig scraperConfig) {
        super(scraperConfig);
        this.commandParametersSettings = commandParametersSettings;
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
            log.info("Settings:\n{}", prettyJson);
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

package com.midrange.scraper.model;

import com.meilisearch.sdk.Index;
import com.meilisearch.sdk.model.*;
import com.midrange.scraper.config.ScraperConfig;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import net.fallingrock.msutil.FilterableAttributesBuilder;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Stream;

@RequiredArgsConstructor
public class MeilisearchSettings {

    private final Index index;
    private final ScraperConfig scraperConfig;

    @Setter
    private List<String> stopwordsAddOns;

    public Settings getSettings() {
        var settings = index.getSettings();

        var configData = new ConfigurationData();

        var stopWords = stopwordsAddOns == null
                ? configData.getStopWords()
                : Stream.concat(Arrays.stream(configData.getStopWords()), stopwordsAddOns.stream())
                        .toArray(String[]::new);

        var typoTolerance = new TypoTolerance()
                .setEnabled(false);

        settings.setDictionary(configData.getDictionary())
                .setStopWords(stopWords)
                .setSearchableAttributes(configData.getSearchableAttributes())
                .setSortableAttributes(configData.getSortableAttributes())
                .setFilterableAttributes(configData.getFilterableAttributes())
                .setDistinctAttribute(configData.getDistinctAttributes())
                .setSynonyms(new HashMap<>(configData.getSynonyms()))
                .setSearchCutoffMs(1500)
                .setPagination(new Pagination(1000))
                .setFilterableAttributesConfig(getFilterableAttributesConfig())
                .setTypoTolerance(typoTolerance)
                .setNonSeparatorTokens(configData.getNonSeparatorTokens())
                .setEmbedders(createEmbedders());

        return settings;
    }

    private static final String DOC_TEMPLATE = """
            A message from {{doc.author}} in {{doc.listname}}: {{doc.subject}} {{doc.body}}
            """;

    private HashMap<String, Embedder> createEmbedders() {
        HashMap<String, Embedder> embedderMap = new HashMap<>();

        if (scraperConfig.isEmbedderEnabled()) {
            Embedder embedder = Embedder.builder()
                                        .model(scraperConfig.getEmbedderModel())
                                        .source(EmbedderSource.OLLAMA)
                                        .url(scraperConfig.getEmbedderUrl())
                                        .documentTemplate(DOC_TEMPLATE)
                                        .documentTemplateMaxBytes(4096)
                                        .apiKey(scraperConfig.getEmbedderKey())
                                        .build();
            embedderMap.put("default", embedder);
        }

        return embedderMap;
    }

    private FilterableAttributesConfig[] getFilterableAttributesConfig() {
        var listnameAttributesConfig = new FilterableAttributesBuilder(Fields.LISTNAME)
                .withComparison(false)
                .withEquality(true)
                .withFacetSearch(true)
                .build();

        var sequenceAttributesConfig = new FilterableAttributesBuilder(Fields.SEQUENCE)
                .withComparison(true)
                .withEquality(false)
                .withFacetSearch(false)
                .build();

        var yearAttributesConfig = new FilterableAttributesBuilder(Fields.YEAR)
                .withComparison(true)
                .withEquality(true)
                .withFacetSearch(true)
                .build();

        return new FilterableAttributesConfig[]{
                listnameAttributesConfig,
                sequenceAttributesConfig,
                yearAttributesConfig
        };
    }
}

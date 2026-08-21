package com.midrange.scraper.model;

import com.meilisearch.sdk.Index;
import com.meilisearch.sdk.model.FilterableAttributesConfig;
import com.meilisearch.sdk.model.Pagination;
import com.meilisearch.sdk.model.Settings;
import com.meilisearch.sdk.model.TypoTolerance;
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

    @Setter
    private List<String> stopwordsAddOns;

    public Settings getSettings() {
        var settings = index.getSettings();

        var configData = new ConfigurationData();

        var stopWords = configData.getStopWords();

        if (stopwordsAddOns != null) {
            stopWords = Stream.concat(Arrays.stream(stopWords),
                                      Arrays.stream(stopwordsAddOns.toArray(String[]::new)))
                              .toArray(String[]::new);
        }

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
                .setNonSeparatorTokens(configData.getNonSeparatorTokens());

        return settings;
    }

    private FilterableAttributesConfig[] getFilterableAttributesConfig() {

        var listnameAttributesConfig = new FilterableAttributesBuilder(Fields.LISTNAME)
                .withComparison(false)
                .withEquality(true)
                .withFacetSearch(true)
                .build();

        var timestampAttributesConfig = new FilterableAttributesBuilder(Fields.SEQUENCE)
                .withComparison(true)
                .withEquality(false)
                .withFacetSearch(false)
                .build();

        var yearAttributesConfig = new FilterableAttributesBuilder(Fields.YEAR)
                .withComparison(true)
                .withEquality(true)
                .withFacetSearch(true)
                .build();

        return new FilterableAttributesConfig[]{listnameAttributesConfig,
                timestampAttributesConfig, yearAttributesConfig};
    }

}

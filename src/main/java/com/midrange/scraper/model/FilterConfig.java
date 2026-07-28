package com.midrange.scraper.model;

import com.meilisearch.sdk.model.FilterableAttributesConfig;
import com.meilisearch.sdk.model.FilterableAttributesFeatures;
import com.meilisearch.sdk.model.FilterableAttributesFilter;
import lombok.Getter;

public class FilterConfig {

    @Getter
    private final FilterableAttributesConfig attributesConfig;
    private final FilterableAttributesFilter attributesFilter;
    private final FilterableAttributesFeatures attributesFeatures;

    public FilterConfig(String field) {
        attributesFilter = new FilterableAttributesFilter();

        attributesFeatures = new FilterableAttributesFeatures();
        attributesFeatures.setFilter(attributesFilter);

        attributesConfig = FilterableAttributesConfig.simple(field);
        attributesConfig.setFeatures(attributesFeatures);
    }

    public FilterConfig setEquality(boolean equality) {
        attributesFilter.setEquality(equality);
        return this;
    }

    public FilterConfig setComparison(boolean comparison) {
        attributesFilter.setComparison(comparison);
        return this;
    }

    public FilterConfig setFacetSearch(boolean facetSearch) {
        attributesFeatures.setFacetSearch(facetSearch);

        return this;
    }
}

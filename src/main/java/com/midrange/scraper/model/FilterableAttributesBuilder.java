package com.midrange.scraper.model;

import com.meilisearch.sdk.model.FilterableAttributesConfig;
import com.meilisearch.sdk.model.FilterableAttributesFeatures;
import com.meilisearch.sdk.model.FilterableAttributesFilter;

public class FilterableAttributesBuilder {

    private final FilterableAttributesConfig attributesConfig;
    private final FilterableAttributesFilter attributesFilter;
    private final FilterableAttributesFeatures attributesFeatures;

    public FilterableAttributesBuilder(String field) {
        attributesFilter = new FilterableAttributesFilter();

        attributesFeatures = new FilterableAttributesFeatures();
        attributesFeatures.setFilter(attributesFilter);

        attributesConfig = FilterableAttributesConfig.simple(field);
        attributesConfig.setFeatures(attributesFeatures);
    }

    public FilterableAttributesConfig build() {
        return attributesConfig;
    }

    public FilterableAttributesBuilder withEquality(boolean equality) {
        attributesFilter.setEquality(equality);
        return this;
    }

    public FilterableAttributesBuilder withComparison(boolean comparison) {
        attributesFilter.setComparison(comparison);
        return this;
    }

    public FilterableAttributesBuilder withFacetSearch(boolean facetSearch) {
        attributesFeatures.setFacetSearch(facetSearch);

        return this;
    }
}

package com.midrange.scraper.config;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.env.Environment;

import java.util.List;

/**
 * ScraperConfig is a configuration class that provides application-wide settings
 * and properties for the scraper. It is responsible for loading and exposing
 * configuration values such as base URLs, directories, search endpoints, and
 * authentication keys from an external `.env` file.
 * <p>
 * This class utilizes Spring annotations for property sourcing and dependency
 * injection, and it is designed to be immutable after initialization.
 * <p>
 * An instance of the Environment is injected to allow access to additional
 * properties as needed.
 * <p>
 * Annotations:
 * - `@Configuration`: Marks the class as a source of bean definitions for the
 * Spring application context.
 * - `@PropertySource("file:.env")`: Specifies the external property file to be
 * loaded.
 * - `@SuppressWarnings("SpringPropertySource")`: Suppresses specific Spring-related
 * warnings.
 * - `@Getter`: Generates getter methods for accessing private fields.
 * <p>
 * Fields sourced from `.env` include:
 * - `BASE_URL`: The base URL for the scraper.
 * - `START_DIR`: The root directory for scraping operations.
 * - `SEARCH_URL`: The endpoint URL for search functionality.
 * - `ADMIN_KEY`: The admin authorization key for accessing restricted resources.
 */
@SuppressWarnings("SpringPropertySource")
@Configuration
@PropertySource("file:.env")
@Getter
public class ScraperConfig {
    private final Environment env;

    @Value("${BASE_URL}")
    private String baseUrl;
    @Value("${START_DIR}")
    private String rootDir;
    @Value("${SEARCH_URL}")
    private String searchUrl;
    @Value("${ADMIN_KEY}")
    private String adminKey;
    @Value("${EMBEDDER_URL:}")
    private String embedderUrl;
    @Value("${EMBEDDER_KEY:}")
    private String embedderKey;
    @Value("${EMBEDDER_MODEL:}")
    private String embedderModel;
    @Value("${VALID_LISTS}")
    private List<String> validLists;

    @Autowired
    public ScraperConfig(Environment env) {
        this.env = env;
    }

    public boolean isEmbedderEnabled() {
        return embedderUrl != null && !embedderUrl.isBlank();
    }
}

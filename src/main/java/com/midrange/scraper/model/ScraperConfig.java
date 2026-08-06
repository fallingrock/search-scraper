package com.midrange.scraper.model;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.env.Environment;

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

    @Autowired
    public ScraperConfig(Environment env) {
        this.env = env;
    }

}

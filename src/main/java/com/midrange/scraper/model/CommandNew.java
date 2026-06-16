package com.midrange.scraper.model;

import com.beust.jcommander.Parameter;
import com.beust.jcommander.Parameters;
import lombok.Getter;

@Getter
@Parameters(commandDescription = "Scrape only new files based on rss feed")
public class CommandNew {
    @Parameter(names = "--clean", description = "Clear last process database rows")
    private boolean clean;
}

package com.midrange.scraper.model.settings;

import com.beust.jcommander.Parameter;
import com.beust.jcommander.Parameters;
import lombok.Getter;

@Getter
@Parameters(commandDescription = "Scrape only new files based on rss feed")
public class CommandParametersNew extends CommandParametersUpdate {
    @Parameter(names = "--clean", description = "Clear last process database rows")
    private boolean clean;
}

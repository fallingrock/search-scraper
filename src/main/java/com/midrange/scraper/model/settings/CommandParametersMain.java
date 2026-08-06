package com.midrange.scraper.model.settings;

import com.beust.jcommander.Parameter;
import lombok.Getter;

@Getter
public class CommandParametersMain {
    @Parameter(names = {"--help", "-h"}, help = true, description = "Show help")
    private boolean help;

    @Parameter(names = {"--verbose", "-v"}, description = "Enable verbose logging")
    private boolean verbose;
}

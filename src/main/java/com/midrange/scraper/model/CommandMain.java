package com.midrange.scraper.model;

import com.beust.jcommander.Parameter;
import lombok.Getter;

@Getter
public class CommandMain {
    @Parameter(names = {"--help", "-h"}, help = true, description = "Show help")
    private boolean help;

    @Parameter(names = {"--verbose", "-v"}, description = "Enable verbose logging")
    private boolean verbose;

    @Parameter(names = {"--test", "-t"}, description = "Test mode (skip waiting for task completion, compact, & snapshot")
    private boolean testMode;
}

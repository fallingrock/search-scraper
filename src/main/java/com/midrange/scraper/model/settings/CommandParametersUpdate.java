package com.midrange.scraper.model.settings;

import com.beust.jcommander.Parameter;
import lombok.Getter;

@Getter
public abstract class CommandParametersUpdate {
    @Parameter(names = {"--test", "-t"}, description = "Test mode (skip waiting for task completion, compact, & snapshot")
    private boolean testMode;
}

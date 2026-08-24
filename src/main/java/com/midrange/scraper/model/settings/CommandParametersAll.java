package com.midrange.scraper.model.settings;

import com.beust.jcommander.IStringConverter;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.Parameters;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

@Parameters(commandDescription = "Scrape all files")
public class CommandParametersAll extends CommandParametersUpdate {
    @Getter
    @Parameter(names = "--lists", listConverter = ListsListConverter.class)
    List<String> lists;

    public static class ListsListConverter implements IStringConverter<List<String>> {

        @Override
        public List<String> convert(String value) {
            return Arrays.asList(value.split(","));
        }
    }
}

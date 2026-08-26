package com.midrange.scraper;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.PropertySource;

@Slf4j
@SpringBootApplication
@PropertySource("classpath:application.properties")
public class IndexerCli {

    static void main(String[] args) {
        if (args.length == 0) {
            log.atError()
               .log("Command not specified");
            SpringApplication.run(IndexerCli.class, "help");
            System.exit(1);
            return;
        }

        if ("-h".equals(args[0]) || "--help".equals(args[0])) {
            args = new String[]{"help"};
        }

        SpringApplication.run(IndexerCli.class, args);
    }
}

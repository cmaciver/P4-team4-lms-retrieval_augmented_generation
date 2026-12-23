package com.project3.lms.catalog.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/** Loads seed data when enabled. */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class SampleData implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleData.class);

    private final DataSource dataSource;
    private final String environment;

    SampleData(DataSource dataSource, @Value("${app.seed.environment}") String environment) {
        this.dataSource = dataSource;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        load(environment);
    }

    public void load(String environment) {
        ClassPathResource file = new ClassPathResource("db/seed/data-" + environment + ".sql");
        if (!file.exists()) {
            log.info("No sample data for environment {}", environment);
            return;
        }
        new ResourceDatabasePopulator(file).execute(dataSource);
        log.info("Loaded sample data for environment {}", environment);
    }
}

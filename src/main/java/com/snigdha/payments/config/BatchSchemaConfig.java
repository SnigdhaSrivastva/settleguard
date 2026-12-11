package com.snigdha.payments.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.DataSourceInitializer;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

/**
 * Creates Spring Batch's metadata tables (BATCH_JOB_INSTANCE, BATCH_STEP_EXECUTION, ...) in DB2
 * using the script that ships with Spring Batch. The script has no "IF NOT EXISTS", so errors
 * from tables that already exist are ignored on later starts.
 */
@Configuration
public class BatchSchemaConfig {

    @Bean
    public DataSourceInitializer batchSchemaInitializer(DataSource dataSource) {
        ResourceDatabasePopulator populator =
                new ResourceDatabasePopulator(new ClassPathResource("org/springframework/batch/core/schema-db2.sql"));
        populator.setContinueOnError(true);
        DataSourceInitializer initializer = new DataSourceInitializer();
        initializer.setDataSource(dataSource);
        initializer.setDatabasePopulator(populator);
        return initializer;
    }
}

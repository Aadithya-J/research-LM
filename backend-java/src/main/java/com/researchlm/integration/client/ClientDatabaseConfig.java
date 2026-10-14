package com.researchlm.integration.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Optional connection to the Next.js BFF database. The Java service keeps its
 * own database as the source of truth, but can mirror processing status into
 * the BFF database while the frontend is being migrated.
 */
@Configuration
@ConditionalOnProperty(name = "app.client-sync.enabled", havingValue = "true")
public class ClientDatabaseConfig {

    @Bean(name = "clientJdbcTemplate")
    JdbcTemplate clientJdbcTemplate(
            @Value("${app.client-sync.database-url}") String url,
            @Value("${app.client-sync.database-username}") String username,
            @Value("${app.client-sync.database-password}") String password) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        return new JdbcTemplate(dataSource);
    }
}

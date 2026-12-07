package com.restaurant.config;

import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.AbstractDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

@Configuration
public class DataSourceConfig {
    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    public HikariDataSource hikariDataSource(DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean
    @Primary
    public DataSource retryingDataSource(HikariDataSource hikariDataSource,
                                         @Value("${DB_HOST:localhost}") String host,
                                         @Value("${DB_PORT:3306}") String port,
                                         @Value("${DB_USER:root}") String user) {
        return new RetryingDataSource(hikariDataSource, host, port, user);
    }

    private static class RetryingDataSource extends AbstractDataSource {
        private static final Logger log = LoggerFactory.getLogger(RetryingDataSource.class);
        private final DataSource delegate;
        private final String host;
        private final String port;
        private final String user;

        private RetryingDataSource(DataSource delegate, String host, String port, String user) {
            this.delegate = delegate;
            this.host = host;
            this.port = port;
            this.user = user;
        }

        @Override
        public Connection getConnection() throws SQLException {
            SQLException last = null;
            for (int attempt = 1; attempt <= 5; attempt++) {
                try {
                    return delegate.getConnection();
                } catch (SQLException | RuntimeException error) {
                    last = error instanceof SQLException sqlException
                            ? sqlException : new SQLException("MySQL connection pool initialization failed", error);
                    log.warn("Database connection attempt {}/5 failed for {}:{} as user '{}': {}",
                            attempt, host, port, user, error.getMessage());
                    if (attempt < 5) {
                        try {
                            Thread.sleep(attempt * 1000L);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            throw new SQLException("Interrupted while retrying MySQL connection", interrupted);
                        }
                    }
                }
            }
            throw new SQLException("Could not connect to MySQL at " + host + ":" + port + " as user '" + user
                    + "' after 5 attempts", last);
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return delegate.getConnection(username, password);
        }
    }
}

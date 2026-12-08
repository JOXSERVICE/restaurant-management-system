package com.restaurant.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class OrderStatusSchemaMigrator implements ApplicationRunner {
    private final JdbcTemplate jdbcTemplate;

    public OrderStatusSchemaMigrator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute((org.springframework.jdbc.core.ConnectionCallback<Void>) connection -> {
            String product = connection.getMetaData().getDatabaseProductName();
            if (!"MySQL".equalsIgnoreCase(product)) return null;

            String dataType;
            long length;
            try (var query = connection.prepareStatement("""
                    SELECT DATA_TYPE, CHARACTER_MAXIMUM_LENGTH
                    FROM information_schema.columns
                    WHERE table_schema = DATABASE()
                      AND table_name = 'restaurant_orders'
                      AND column_name = 'status'
                    """);
                 var result = query.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalStateException("restaurant_orders.status was not found during schema migration");
                }
                dataType = result.getString("DATA_TYPE");
                length = result.getLong("CHARACTER_MAXIMUM_LENGTH");
            }
            if (!"varchar".equalsIgnoreCase(dataType) || length < 20) {
                try (var statement = connection.createStatement()) {
                    statement.execute("ALTER TABLE restaurant_orders MODIFY COLUMN status VARCHAR(20) NOT NULL");
                }
            }
            return null;
        });
    }
}

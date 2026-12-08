package com.restaurant.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class LegacyOrderItemsMigrator {
    private static final Logger log = LoggerFactory.getLogger(LegacyOrderItemsMigrator.class);
    private final JdbcTemplate jdbcTemplate;

    public LegacyOrderItemsMigrator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void migrate() {
        if (!legacyTableExists()) return;

        int migrated = jdbcTemplate.update("""
                INSERT INTO order_items (order_id, item_id, quantity, item_name_snapshot, unit_price)
                SELECT legacy.order_id, legacy.item_id, COUNT(*),
                       menu.name, menu.price
                FROM order_menu_items legacy
                JOIN menu_item menu ON menu.itemid = legacy.item_id
                WHERE NOT EXISTS (
                    SELECT 1 FROM order_items existing
                    WHERE existing.order_id = legacy.order_id
                      AND existing.item_id = legacy.item_id
                )
                GROUP BY legacy.order_id, legacy.item_id, menu.name, menu.price
                """);
        jdbcTemplate.update("""
                UPDATE restaurant_orders ro
                SET ro.total = COALESCE((
                    SELECT SUM(oi.unit_price * oi.quantity)
                    FROM order_items oi
                    WHERE oi.order_id = ro.orderid
                ), 0)
                """);
        if (migrated > 0) {
            log.info("Migrated {} legacy order item line(s) from order_menu_items to order_items", migrated);
        }
    }

    private boolean legacyTableExists() {
        return Boolean.TRUE.equals(jdbcTemplate.execute((ConnectionCallback<Boolean>) connection -> {
            try (var tables = connection.getMetaData().getTables(
                    connection.getCatalog(), null, "%", new String[]{"TABLE"})) {
                while (tables.next()) {
                    if ("order_menu_items".equalsIgnoreCase(tables.getString("TABLE_NAME"))) return true;
                }
            }
            return false;
        }));
    }
}

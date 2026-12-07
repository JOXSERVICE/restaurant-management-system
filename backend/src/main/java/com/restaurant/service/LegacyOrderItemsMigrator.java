package com.restaurant.service;

import com.restaurant.domain.MenuItem;
import com.restaurant.domain.Order;
import com.restaurant.repository.MenuItemRepository;
import com.restaurant.repository.OrderItemRepository;
import com.restaurant.repository.OrderRepository;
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
    private final OrderRepository orderRepository;
    private final MenuItemRepository menuItemRepository;
    private final OrderItemRepository orderItemRepository;

    public LegacyOrderItemsMigrator(JdbcTemplate jdbcTemplate,
                                    OrderRepository orderRepository, MenuItemRepository menuItemRepository,
                                    OrderItemRepository orderItemRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.orderRepository = orderRepository;
        this.menuItemRepository = menuItemRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional
    public void migrate() {
        if (!legacyTableExists()) return;

        var legacyLines = jdbcTemplate.query("""
                SELECT order_id, item_id, COUNT(*) AS quantity
                FROM order_menu_items
                GROUP BY order_id, item_id
                ORDER BY order_id, item_id
                """, (row, index) -> new LegacyLine(
                row.getLong("order_id"), row.getLong("item_id"), row.getInt("quantity")));

        int migrated = 0;
        for (LegacyLine line : legacyLines) {
            Order order = orderRepository.findById(line.orderId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Legacy order item references missing order " + line.orderId()));
            MenuItem menuItem = menuItemRepository.findById(line.itemId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Legacy order item references missing menu item " + line.itemId()));
            if (orderItemRepository.findByOrderOrderIDAndMenuItemItemID(line.orderId(), line.itemId()).isPresent()) {
                continue;
            }
            order.addOrIncreaseItem(menuItem, line.quantity());
            orderRepository.save(order);
            migrated++;
        }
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
                return false;
            }
        }));
    }

    private record LegacyLine(long orderId, long itemId, int quantity) {}
}

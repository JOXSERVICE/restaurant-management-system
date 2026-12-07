package com.restaurant.service;

import com.restaurant.domain.*;
import com.restaurant.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Component
public class SeedDataRunner implements CommandLineRunner {
    private final MenuRepository menuRepository;
    private final MenuItemRepository menuItemRepository;
    private final ChefRepository chefRepository;
    private final CashierRepository cashierRepository;
    private final CustomerRepository customerRepository;
    private final ManagerRepository managerRepository;
    private final LegacyOrderItemsMigrator legacyOrderItemsMigrator;
    private final JdbcTemplate jdbcTemplate;

    public SeedDataRunner(MenuRepository menuRepository, MenuItemRepository menuItemRepository,
                          ChefRepository chefRepository, CashierRepository cashierRepository,
                          CustomerRepository customerRepository, ManagerRepository managerRepository,
                          LegacyOrderItemsMigrator legacyOrderItemsMigrator, JdbcTemplate jdbcTemplate) {
        this.menuRepository = menuRepository;
        this.menuItemRepository = menuItemRepository;
        this.chefRepository = chefRepository;
        this.cashierRepository = cashierRepository;
        this.customerRepository = customerRepository;
        this.managerRepository = managerRepository;
        this.legacyOrderItemsMigrator = legacyOrderItemsMigrator;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (menuRepository.count() == 0) menuRepository.save(new Menu());
        if (managerRepository.count() == 0) managerRepository.save(new Manager("Restaurant Manager"));
        Manager defaultManager = managerRepository.findAll().get(0);
        menuItemRepository.findAll().forEach(item -> {
            item.backfillLegacyOwnerAndAvailability(defaultManager);
            menuItemRepository.save(item);
        });
        if (menuItemRepository.count() == 0) {
            Menu menu = menuRepository.findAll().get(0);
            List.of(
                    new MenuItem("Classic Cheeseburger", "Grilled beef, aged cheddar, lettuce, and house sauce.", price("12.50"), menu, defaultManager),
                    new MenuItem("Grilled Chicken Sandwich", "Grilled chicken, greens, and herb mayonnaise.", price("11.00"), menu, defaultManager),
                    new MenuItem("Margherita Pizza", "Tomato, mozzarella, basil, and olive oil.", price("14.00"), menu, defaultManager),
                    new MenuItem("Pepperoni Pizza", "Tomato, mozzarella, and spicy pepperoni.", price("16.50"), menu, defaultManager),
                    new MenuItem("Caesar Salad", "Romaine, parmesan, croutons, and Caesar dressing.", price("9.50"), menu, defaultManager),
                    new MenuItem("Fish and Chips", "Crisp battered fish with golden fries.", price("15.00"), menu, defaultManager),
                    new MenuItem("Tomato Basil Soup", "Slow-simmered tomato soup with fresh basil.", price("7.00"), menu, defaultManager),
                    new MenuItem("French Fries", "Hand-cut fries seasoned with sea salt.", price("4.50"), menu, defaultManager),
                    new MenuItem("Chocolate Brownie", "Warm chocolate brownie with cocoa.", price("6.00"), menu, defaultManager),
                    new MenuItem("Lemonade", "Fresh lemon juice with a touch of sweetness.", price("3.50"), menu, defaultManager)
            ).forEach(menuItemRepository::save);
        }
        if (chefRepository.count() == 0) chefRepository.save(new Chef("Alex Chef"));
        if (cashierRepository.count() == 0) cashierRepository.save(new Cashier("Jordan Cashier"));
        if (customerRepository.count() == 0) {
            Menu menu = menuRepository.findAll().get(0);
            customerRepository.saveAll(List.of(
                    new Customer("Taylor Customer", menu), new Customer("Morgan Customer", menu)));
        }
        legacyOrderItemsMigrator.migrate();
        allowUnassignedChefForNewOrders();
        enforceManagerOwnershipConstraint();
    }

    private BigDecimal price(String value) { return new BigDecimal(value); }

    private void allowUnassignedChefForNewOrders() {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            String product = connection.getMetaData().getDatabaseProductName();
            String statement = switch (product) {
                case "H2" -> "ALTER TABLE restaurant_orders ALTER COLUMN chef_id DROP NOT NULL";
                case "MySQL" -> "ALTER TABLE restaurant_orders MODIFY chef_id BIGINT NULL";
                default -> throw new IllegalStateException(
                        "Cannot make chef assignment optional on database " + product);
            };
            try (var sql = connection.createStatement()) {
                sql.execute(statement);
            }
            return null;
        });
    }

    private void enforceManagerOwnershipConstraint() {
        menuItemRepository.flush();
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            String product = connection.getMetaData().getDatabaseProductName();
            String statement = switch (product) {
                case "H2" -> "ALTER TABLE menu_item ALTER COLUMN created_by_manager_id SET NOT NULL";
                case "MySQL" -> "ALTER TABLE menu_item MODIFY created_by_manager_id BIGINT NOT NULL";
                default -> throw new IllegalStateException(
                        "Cannot enforce menu item manager ownership on database " + product);
            };
            try (var sql = connection.createStatement()) {
                sql.execute(statement);
            }
            return null;
        });
    }
}

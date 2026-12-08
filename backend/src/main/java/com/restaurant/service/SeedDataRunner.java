package com.restaurant.service;

import com.restaurant.domain.*;
import com.restaurant.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.beans.factory.annotation.Value;

import java.math.BigDecimal;
import java.util.List;
import java.security.SecureRandom;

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
    private final StaffUserRepository staffUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;
    private final String managerPassword;
    private final String chefPassword;
    private final String cashierPassword;
    private final CategoryRepository categoryRepository;

    public SeedDataRunner(MenuRepository menuRepository, MenuItemRepository menuItemRepository,
                          ChefRepository chefRepository, CashierRepository cashierRepository,
                          CustomerRepository customerRepository, ManagerRepository managerRepository,
                          LegacyOrderItemsMigrator legacyOrderItemsMigrator, JdbcTemplate jdbcTemplate,
                          StaffUserRepository staffUserRepository, PasswordEncoder passwordEncoder,
                          @Value("${ADMIN_PASSWORD:}") String adminPassword,
                          @Value("${MANAGER_PASSWORD:}") String managerPassword,
                          @Value("${CHEF_PASSWORD:}") String chefPassword,
                          @Value("${CASHIER_PASSWORD:}") String cashierPassword,
                          CategoryRepository categoryRepository) {
        this.menuRepository = menuRepository;
        this.menuItemRepository = menuItemRepository;
        this.chefRepository = chefRepository;
        this.cashierRepository = cashierRepository;
        this.customerRepository = customerRepository;
        this.managerRepository = managerRepository;
        this.legacyOrderItemsMigrator = legacyOrderItemsMigrator;
        this.jdbcTemplate = jdbcTemplate;
        this.staffUserRepository = staffUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
        this.managerPassword = managerPassword;
        this.chefPassword = chefPassword;
        this.cashierPassword = cashierPassword;
        this.categoryRepository = categoryRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (menuRepository.count() == 0) menuRepository.save(new Menu());
        if (managerRepository.count() == 0) managerRepository.save(new Manager("Restaurant Manager"));
        Manager defaultManager = managerRepository.findAll().get(0);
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
        backfillMenuCatalog(defaultManager);
        seedStaffUsers();
        legacyOrderItemsMigrator.migrate();
        allowUnassignedChefForNewOrders();
        enforceManagerOwnershipConstraint();
    }

    private BigDecimal price(String value) { return new BigDecimal(value); }

    private void seedStaffUsers() {
        seedStaffUser("admin", adminPassword, StaffRole.ADMIN);
        seedStaffUser("manager", managerPassword, StaffRole.MANAGER);
        seedStaffUser("chef", chefPassword, StaffRole.CHEF);
        seedStaffUser("cashier", cashierPassword, StaffRole.CASHIER);
    }

    private void seedStaffUser(String username, String configuredPassword, StaffRole role) {
        if (staffUserRepository.findByUsernameIgnoreCase(username).isPresent()) return;
        String password = configuredPassword == null || configuredPassword.isBlank()
                ? generatePassword() : configuredPassword;
        StaffUser user = new StaffUser(username, passwordEncoder.encode(password), role);
        staffUserRepository.save(user);
        if (configuredPassword == null || configuredPassword.isBlank()) {
            System.out.printf("%n[SECURITY] Generated %s password: %s%n", role.name(), password);
        }
    }

    private String generatePassword() {
        SecureRandom random = new SecureRandom();
        byte[] bytes = new byte[18];
        random.nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void backfillMenuCatalog(Manager defaultManager) {
        List<String> categoryNames = List.of(
                "Starters", "Mains", "Pizza", "Burgers", "Sides", "Drinks", "Desserts");
        for (int i = 0; i < categoryNames.size(); i++) {
            String name = categoryNames.get(i);
            int sortOrder = i;
            categoryRepository.findByNameIgnoreCase(name).orElseGet(
                    () -> categoryRepository.save(new Category(name, sortOrder)));
        }

        jdbcTemplate.update(
                "UPDATE menu_item SET created_by_manager_id = COALESCE(created_by_manager_id, ?)",
                defaultManager.getManagerID());
        jdbcTemplate.update("UPDATE menu_item SET is_available = TRUE WHERE is_available IS NULL");
        jdbcTemplate.update("UPDATE menu_item SET is_active = TRUE WHERE is_active IS NULL");

        record CatalogValue(String name, String slug, String category, String description) {}
        List<CatalogValue> values = List.of(
                new CatalogValue("caesar salad", "caesar-salad", "Starters", "Crisp romaine, parmesan, croutons, and classic Caesar dressing."),
                new CatalogValue("chocolate brownie", "chocolate-brownie", "Desserts", "A warm, fudgy chocolate brownie finished with rich cocoa."),
                new CatalogValue("classic cheeseburger", "classic-cheeseburger", "Burgers", "Grilled beef, aged cheddar, crisp lettuce, and house sauce."),
                new CatalogValue("fish and chips", "fish-and-chips", "Sides", "Golden battered fish served with crisp, seasoned fries."),
                new CatalogValue("french fries", "french-fries", "Sides", "Hand-cut fries fried crisp and seasoned with sea salt."),
                new CatalogValue("grilled chicken sandwich", "grilled-chicken-sandwich", "Burgers", "Tender grilled chicken with greens and herb mayonnaise."),
                new CatalogValue("lemonade", "lemonade", "Drinks", "Fresh lemon juice balanced with a refreshing touch of sweetness."),
                new CatalogValue("margherita pizza", "margherita-pizza", "Pizza", "Tomato, mozzarella, fresh basil, and olive oil."),
                new CatalogValue("pepperoni pizza", "pepperoni-pizza", "Pizza", "Tomato and mozzarella topped with savory, spicy pepperoni."),
                new CatalogValue("tomato basil soup", "tomato-basil-soup", "Starters", "Slow-simmered tomatoes blended with fresh basil."));

        for (CatalogValue value : values) {
            jdbcTemplate.update("""
                    UPDATE menu_item mi
                    SET mi.description = COALESCE(NULLIF(mi.description, ''), ?),
                        mi.image_url = COALESCE(NULLIF(mi.image_url, ''), ?),
                        mi.thumbnail_url = COALESCE(NULLIF(mi.thumbnail_url, ''), ?),
                        mi.category_id = COALESCE(mi.category_id,
                            (SELECT c.categoryid FROM category c WHERE LOWER(c.name) = LOWER(?) LIMIT 1))
                    WHERE LOWER(TRIM(mi.name)) = LOWER(?)
                    """, value.description(), "/seed-images/" + value.slug() + ".svg",
                    "/seed-images/" + value.slug() + ".svg", value.category(), value.name());
        }

        try {
            jdbcTemplate.update("""
                    DELETE FROM menu_item
                    WHERE LOWER(name) = 'tt'
                      AND NOT EXISTS (SELECT 1 FROM order_items oi WHERE oi.item_id = menu_item.itemid)
                    """);
        } catch (RuntimeException ignored) {
            // The legacy table may not exist yet while Hibernate is completing schema creation.
        }
    }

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

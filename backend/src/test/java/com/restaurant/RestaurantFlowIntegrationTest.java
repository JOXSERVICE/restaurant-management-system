package com.restaurant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurant.repository.CustomerRepository;
import com.restaurant.repository.ChefRepository;
import com.restaurant.repository.ManagerRepository;
import com.restaurant.repository.MenuItemRepository;
import com.restaurant.repository.OrderItemRepository;
import com.restaurant.repository.OrderRepository;
import com.restaurant.domain.DineInOrder;
import com.restaurant.service.LegacyOrderItemsMigrator;
import com.restaurant.service.SeedDataRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RestaurantFlowIntegrationTest {
    @Autowired private TestRestTemplate http;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private SeedDataRunner seedDataRunner;
    @Autowired private MenuItemRepository menuItemRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ChefRepository chefRepository;
    @Autowired private ManagerRepository managerRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private LegacyOrderItemsMigrator legacyOrderItemsMigrator;

    @Test
    void runningSeederAgainDoesNotDuplicateInitialData() {
        long menuItemCount = menuItemRepository.count();
        assertThat(menuItemCount).isGreaterThanOrEqualTo(10);
        assertThat(customerRepository.count()).isEqualTo(2);
        assertThat(managerRepository.count()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT IS_NULLABLE FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'MENU_ITEM' AND COLUMN_NAME = 'CREATED_BY_MANAGER_ID'
                """, String.class)).isEqualTo("NO");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT IS_NULLABLE FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'RESTAURANT_ORDERS' AND COLUMN_NAME = 'CHEF_ID'
                """, String.class)).isEqualTo("YES");
        jdbcTemplate.update("UPDATE restaurant_orders SET chef_id = ? WHERE chef_id IS NULL",
                chefRepository.findAll().get(0).getChefID());
        jdbcTemplate.execute("ALTER TABLE restaurant_orders ALTER COLUMN chef_id SET NOT NULL");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT IS_NULLABLE FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'RESTAURANT_ORDERS' AND COLUMN_NAME = 'CHEF_ID'
                """, String.class)).isEqualTo("NO");
        seedDataRunner.run();
        assertThat(menuItemRepository.count()).isEqualTo(menuItemCount);
        assertThat(customerRepository.count()).isEqualTo(2);
        assertThat(managerRepository.count()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT IS_NULLABLE FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'MENU_ITEM' AND COLUMN_NAME = 'CREATED_BY_MANAGER_ID'
                """, String.class)).isEqualTo("NO");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT IS_NULLABLE FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'RESTAURANT_ORDERS' AND COLUMN_NAME = 'CHEF_ID'
                """, String.class)).isEqualTo("YES");
    }

    @Test
    @Transactional
    void migratesLegacyOrderLinesAsSnapshotItemsAndIsIdempotent() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS order_menu_items (
                    order_id BIGINT NOT NULL,
                    item_id BIGINT NOT NULL
                )
                """);
        var customer = customerRepository.findAll().get(0);
        var menuItem = menuItemRepository.findAllByOrderByNameAsc().get(0);
        var order = orderRepository.saveAndFlush(new DineInOrder(customer, 8));
        jdbcTemplate.update("INSERT INTO order_menu_items (order_id, item_id) VALUES (?, ?)",
                order.getOrderID(), menuItem.getItemID());
        jdbcTemplate.update("INSERT INTO order_menu_items (order_id, item_id) VALUES (?, ?)",
                order.getOrderID(), menuItem.getItemID());

        legacyOrderItemsMigrator.migrate();
        var migrated = orderItemRepository.findByOrderOrderIDAndMenuItemItemID(
                order.getOrderID(), menuItem.getItemID()).orElseThrow();
        assertThat(migrated.getQuantity()).isEqualTo(2);
        assertThat(migrated.getItemNameSnapshot()).isEqualTo(menuItem.getName());
        assertThat(migrated.getUnitPrice()).isEqualByComparingTo(menuItem.getPrice());

        legacyOrderItemsMigrator.migrate();
        assertThat(orderItemRepository.findByOrderOrderIDAndMenuItemItemID(
                order.getOrderID(), menuItem.getItemID()).orElseThrow().getQuantity()).isEqualTo(2);
    }

    @Test
    void seededMenuAndFullDineInCashFlowAreAvailableOverHttp() throws Exception {
        ResponseEntity<String> menuResponse = http.getForEntity("/api/menu", String.class);
        assertThat(menuResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode menu = objectMapper.readTree(menuResponse.getBody());
        assertThat(menu).hasSize(10);

        JsonNode customers = objectMapper.readTree(http.getForObject("/api/customers", String.class));
        long customerId = customers.get(0).get("customerID").asLong();
        long itemId = menu.get(0).get("itemID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/orders",
                Map.of("customerId", customerId, "orderType", "DINE_IN", "items",
                        List.of(Map.of("itemId", itemId, "quantity", 1)), "tableNumber", 4),
                String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode order = objectMapper.readTree(created.getBody());
        long orderId = order.get("orderId").asLong();
        assertThat(order.get("status").asText()).isEqualTo("NEW");
        assertThat(order.get("chefId").isNull()).isTrue();

        assertThat(http.exchange("/api/chef/orders/" + orderId + "/prepare", HttpMethod.PUT,
                new HttpEntity<>(Map.of("chefId", chefRepository.findAll().get(0).getChefID())), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(http.exchange("/api/chef/orders/" + orderId + "/ready", HttpMethod.PUT, null, String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(http.getForEntity("/api/chef/orders", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(http.getForEntity("/api/payments/pending", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(http.postForEntity("/api/payments/request", Map.of("orderId", orderId), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> payment = http.postForEntity("/api/payments",
                Map.of("orderId", orderId, "method", "CASH", "cashReceived", 30.00), String.class);
        assertThat(payment.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode paymentJson = objectMapper.readTree(payment.getBody());
        assertThat(paymentJson.get("change").asDouble()).isGreaterThanOrEqualTo(0);
        assertThat(objectMapper.readTree(http.getForObject("/api/orders/" + orderId, String.class))
                .get("status").asText()).isEqualTo("PAID");
        assertThat(http.getForEntity("/api/payments/" + orderId + "/receipt", String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void rejectsOrderTypeMissingItsRequiredDetail() {
        JsonNode customers;
        try {
            customers = objectMapper.readTree(http.getForObject("/api/customers", String.class));
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
        ResponseEntity<String> response = http.postForEntity("/api/orders",
                Map.of("customerId", customers.get(0).get("customerID").asLong(),
                        "orderType", "DINE_IN", "items", List.of(Map.of("itemId", 1, "quantity", 1))), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("tableNumber");
    }

    @Test
    void mergesDuplicateOrderItemsAndLocksItemsAfterPreparationStarts() throws Exception {
        JsonNode menu = objectMapper.readTree(http.getForObject("/api/menu", String.class));
        long customerId = objectMapper.readTree(http.getForObject("/api/customers", String.class))
                .get(0).get("customerID").asLong();
        long itemId = menu.get(0).get("itemID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/orders",
                Map.of("customerId", customerId, "orderType", "DINE_IN", "items", List.of(
                        Map.of("itemId", itemId, "quantity", 1),
                        Map.of("itemId", itemId, "quantity", 2)), "tableNumber", 5), String.class);
        JsonNode order = objectMapper.readTree(created.getBody());
        long orderId = order.get("orderId").asLong();
        assertThat(order.get("items")).hasSize(1);
        assertThat(order.get("items").get(0).get("quantity").asInt()).isEqualTo(3);
        assertThat(order.get("items").get(0).get("itemNameSnapshot").asText()).isEqualTo(menu.get(0).get("name").asText());
        assertThat(order.get("items").get(0).get("unitPrice").decimalValue())
                .isEqualByComparingTo(menu.get(0).get("price").decimalValue());

        ResponseEntity<String> increased = http.postForEntity("/api/orders/" + orderId + "/items",
                Map.of("itemId", itemId, "quantity", 2), String.class);
        assertThat(objectMapper.readTree(increased.getBody()).get("items").get(0).get("quantity").asInt()).isEqualTo(5);

        http.exchange("/api/chef/orders/" + orderId + "/prepare", HttpMethod.PUT,
                new HttpEntity<>(Map.of("chefId", chefRepository.findAll().get(0).getChefID())), String.class);
        ResponseEntity<String> rejected = http.postForEntity("/api/orders/" + orderId + "/items",
                Map.of("itemId", itemId, "quantity", 1), String.class);
        assertThat(rejected.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void managerCanCreateAndDeactivateMenuItemsWithoutHardDeletingThem() throws Exception {
        long menuId = objectMapper.readTree(http.getForObject("/api/menus", String.class)).get(0).get("menuID").asLong();
        long managerId = objectMapper.readTree(http.getForObject("/api/managers", String.class))
                .get(0).get("managerID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/menu/items",
                Map.of("name", "Truffle Pizza", "description", "Demo menu addition",
                        "price", 19.50, "available", true, "menuId", menuId, "managerId", managerId), String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode item = objectMapper.readTree(created.getBody());
        long itemId = item.get("itemID").asLong();
        assertThat(item.get("createdByManagerID").asLong()).isEqualTo(managerId);

        ResponseEntity<String> deactivated = http.exchange("/api/menu/items/" + itemId + "?managerId=" + managerId,
                HttpMethod.DELETE, null, String.class);
        assertThat(deactivated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(objectMapper.readTree(deactivated.getBody()).get("active").asBoolean()).isFalse();
        assertThat(menuItemRepository.existsById(itemId)).isTrue();
        assertThat(objectMapper.readTree(http.getForObject("/api/menu", String.class)).findValuesAsText("name"))
                .doesNotContain("Truffle Pizza");
    }

    @Test
    void menuDeleteHardDeletesUnreferencedItemsAndArchivesItemsWithOrderHistory() throws Exception {
        long menuId = objectMapper.readTree(http.getForObject("/api/menus", String.class))
                .get(0).get("menuID").asLong();
        long managerId = managerRepository.findAll().get(0).getManagerID();
        ResponseEntity<String> created = http.postForEntity("/api/menu/items",
                Map.of("name", "Delete Me Item", "description", "A removable test dish",
                        "imageUrl", "/seed-images/placeholder.svg", "price", 3.25,
                        "available", true, "menuId", menuId, "managerId", managerId), String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode createdItem = objectMapper.readTree(created.getBody());
        long deletableId = createdItem.get("itemID").asLong();
        assertThat(createdItem.get("imageUrl").asText()).isEqualTo("/seed-images/placeholder.svg");

        ResponseEntity<String> deleted = http.exchange("/api/menu/" + deletableId + "?managerId=" + managerId,
                HttpMethod.DELETE, null, String.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(objectMapper.readTree(deleted.getBody()).get("deleted").asBoolean()).isTrue();
        assertThat(menuItemRepository.existsById(deletableId)).isFalse();

        ResponseEntity<String> historical = http.postForEntity("/api/menu/items",
                Map.of("name", "Historical Test Item", "description", "Keep this for order history",
                        "price", 4.25, "available", true, "menuId", menuId, "managerId", managerId), String.class);
        long historicalItemId = objectMapper.readTree(historical.getBody()).get("itemID").asLong();
        long customerId = customerRepository.findAll().get(0).getCustomerID();
        http.postForEntity("/api/orders", Map.of(
                "customerId", customerId, "orderType", "DINE_IN", "tableNumber", 19,
                "items", List.of(Map.of("itemId", historicalItemId, "quantity", 1))), String.class);

        ResponseEntity<String> archived = http.exchange(
                "/api/menu/" + historicalItemId + "?managerId=" + managerId, HttpMethod.DELETE, null, String.class);
        assertThat(archived.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(objectMapper.readTree(archived.getBody()).get("deleted").asBoolean()).isFalse();
        assertThat(menuItemRepository.findById(historicalItemId).orElseThrow().isActive()).isFalse();
    }

    @Test
    void adminArchivesANewOrderWithoutDeletingItsHistory() throws Exception {
        JsonNode menu = objectMapper.readTree(http.getForObject("/api/menu", String.class));
        long customerId = objectMapper.readTree(http.getForObject("/api/customers", String.class))
                .get(0).get("customerID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/orders",
                Map.of("customerId", customerId, "orderType", "DINE_IN", "items",
                        List.of(Map.of("itemId", menu.get(0).get("itemID").asLong(), "quantity", 1)),
                        "tableNumber", 2), String.class);
        long orderId = objectMapper.readTree(created.getBody()).get("orderId").asLong();

        ResponseEntity<String> updated = http.exchange("/api/orders/" + orderId, HttpMethod.DELETE, null, String.class);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(objectMapper.readTree(updated.getBody()).get("status").asText()).isEqualTo("CANCELLED");
        assertThat(objectMapper.readTree(updated.getBody()).get("cancelledAt").isNull()).isFalse();
        assertThat(objectMapper.readTree(http.getForObject("/api/orders/" + orderId, String.class))
                .get("status").asText()).isEqualTo("CANCELLED");
    }

    @Test
    void cannotArchivePaidOrderAndItsReceiptRemainsAvailable() throws Exception {
        JsonNode menu = objectMapper.readTree(http.getForObject("/api/menu", String.class));
        long customerId = objectMapper.readTree(http.getForObject("/api/customers", String.class))
                .get(0).get("customerID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/orders",
                Map.of("customerId", customerId, "orderType", "DINE_IN", "items",
                        List.of(Map.of("itemId", menu.get(0).get("itemID").asLong(), "quantity", 1)),
                        "tableNumber", 3), String.class);
        long orderId = objectMapper.readTree(created.getBody()).get("orderId").asLong();
        http.exchange("/api/chef/orders/" + orderId + "/prepare", HttpMethod.PUT,
                new HttpEntity<>(Map.of("chefId", chefRepository.findAll().get(0).getChefID())), String.class);
        http.exchange("/api/chef/orders/" + orderId + "/ready", HttpMethod.PUT, null, String.class);
        assertThat(http.postForEntity("/api/payments",
                Map.of("orderId", orderId, "method", "CASH", "cashReceived", 50.00), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(http.exchange("/api/orders/" + orderId, HttpMethod.DELETE, null, String.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(http.getForEntity("/api/payments/" + orderId + "/receipt", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void allowsOrderRequestsFromViteUsingEitherLoopbackHostname() {
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin("http://127.0.0.1:5173");
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> request = new HttpEntity<>(
                "{\"customerId\":1,\"orderType\":\"DINE_IN\",\"items\":[{\"itemId\":1,\"quantity\":1}]}", headers);

        ResponseEntity<String> response = http.postForEntity("/api/orders", request, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://127.0.0.1:5173");
        assertThat(response.getBody()).contains("tableNumber");
    }

    @Test
    void allowsLanOriginForViteProxyPreflight() {
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin("http://192.168.1.4:5173");
        headers.set("Access-Control-Request-Method", "POST");
        headers.set("Access-Control-Request-Headers", "content-type");
        HttpEntity<Void> request = new HttpEntity<>(headers);

        ResponseEntity<String> response = http.exchange("/api/orders", HttpMethod.OPTIONS, request, String.class);

        assertThat(response.getStatusCode()).isIn(HttpStatus.OK, HttpStatus.NO_CONTENT);
        assertThat(response.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://192.168.1.4:5173");
        assertThat(response.getHeaders().getAccessControlAllowMethods()).contains(HttpMethod.POST);
    }

    @Test
    void allowsLanOriginForOrderAndChefRequests() {
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin("http://192.168.1.4:5173");
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> orderRequest = new HttpEntity<>(
                "{\"customerId\":1,\"orderType\":\"DINE_IN\",\"items\":[{\"itemId\":1,\"quantity\":1}]}",
                headers);
        ResponseEntity<String> orderResponse = http.postForEntity("/api/orders", orderRequest, String.class);
        assertThat(orderResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(orderResponse.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://192.168.1.4:5173");

        HttpEntity<Map<String, Integer>> chefRequest = new HttpEntity<>(Map.of("chefId", 1), headers);
        ResponseEntity<String> chefResponse = http.exchange(
                "/api/chef/orders/99999999/prepare", HttpMethod.PUT, chefRequest, String.class);
        assertThat(chefResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(chefResponse.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://192.168.1.4:5173");
    }

    @Test
    void supportsTakeawayCardPaymentWithoutCollectingCardNumber() throws Exception {
        JsonNode menu = objectMapper.readTree(http.getForObject("/api/menu", String.class));
        long customerId = objectMapper.readTree(http.getForObject("/api/customers", String.class))
                .get(0).get("customerID").asLong();
        long itemId = menu.get(0).get("itemID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/orders",
                Map.of("customerId", customerId, "orderType", "TAKEAWAY", "items",
                        List.of(Map.of("itemId", itemId, "quantity", 1)),
                        "pickupAt", "2026-12-07T18:30:00"), String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode order = objectMapper.readTree(created.getBody());
        long orderId = order.get("orderId").asLong();

        http.exchange("/api/chef/orders/" + orderId + "/prepare", HttpMethod.PUT,
                new HttpEntity<>(Map.of("chefId", chefRepository.findAll().get(0).getChefID())), String.class);
        http.exchange("/api/chef/orders/" + orderId + "/ready", HttpMethod.PUT, null, String.class);
        ResponseEntity<String> payment = http.postForEntity("/api/payments",
                Map.of("orderId", orderId, "method", "CARD", "cardLast4", "1111"), String.class);
        assertThat(payment.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode paymentJson = objectMapper.readTree(payment.getBody());
        assertThat(paymentJson.get("cardLast4").asText()).isEqualTo("1111");
        assertThat(paymentJson.get("gatewayReference").asText()).startsWith("DEMO-");
        JsonNode receipt = objectMapper.readTree(http.getForObject("/api/payments/" + orderId + "/receipt", String.class));
        assertThat(receipt.get("cardLast4").asText()).isEqualTo("1111");
        assertThat(receipt.has("cardNumber")).isFalse();
    }
}

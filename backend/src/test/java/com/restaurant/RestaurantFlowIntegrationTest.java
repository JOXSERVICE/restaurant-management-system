package com.restaurant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurant.repository.CustomerRepository;
import com.restaurant.repository.MenuItemRepository;
import com.restaurant.service.SeedDataRunner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RestaurantFlowIntegrationTest {
    @Autowired private TestRestTemplate http;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private SeedDataRunner seedDataRunner;
    @Autowired private MenuItemRepository menuItemRepository;
    @Autowired private CustomerRepository customerRepository;

    @Test
    void runningSeederAgainDoesNotDuplicateInitialData() {
        assertThat(menuItemRepository.count()).isEqualTo(10);
        assertThat(customerRepository.count()).isEqualTo(2);
        seedDataRunner.run();
        assertThat(menuItemRepository.count()).isEqualTo(10);
        assertThat(customerRepository.count()).isEqualTo(2);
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
                Map.of("customerId", customerId, "orderType", "DINE_IN", "items", new long[]{itemId}, "tableNumber", 4),
                String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode order = objectMapper.readTree(created.getBody());
        long orderId = order.get("orderId").asLong();
        assertThat(order.get("status").asText()).isEqualTo("NEW");

        assertThat(http.exchange("/api/chef/orders/" + orderId + "/prepare", HttpMethod.PUT, null, String.class)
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
                        "orderType", "DINE_IN", "items", new long[]{1}), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("tableNumber is required");
    }

    @Test
    void adminCanUpdateAnOrderStatusAndDeleteTheOrder() throws Exception {
        JsonNode menu = objectMapper.readTree(http.getForObject("/api/menu", String.class));
        long customerId = objectMapper.readTree(http.getForObject("/api/customers", String.class))
                .get(0).get("customerID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/orders",
                Map.of("customerId", customerId, "orderType", "DINE_IN", "items",
                        new long[]{menu.get(0).get("itemID").asLong()}, "tableNumber", 2), String.class);
        long orderId = objectMapper.readTree(created.getBody()).get("orderId").asLong();

        ResponseEntity<String> updated = http.exchange("/api/orders/" + orderId + "/status", HttpMethod.PUT,
                new HttpEntity<>(Map.of("status", "CANCELLED")), String.class);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(objectMapper.readTree(updated.getBody()).get("status").asText()).isEqualTo("CANCELLED");

        assertThat(http.exchange("/api/orders/" + orderId, HttpMethod.DELETE, null, String.class)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(http.getForEntity("/api/orders/" + orderId, String.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void deletingPaidOrderAlsoRemovesItsPaymentRecord() throws Exception {
        JsonNode menu = objectMapper.readTree(http.getForObject("/api/menu", String.class));
        long customerId = objectMapper.readTree(http.getForObject("/api/customers", String.class))
                .get(0).get("customerID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/orders",
                Map.of("customerId", customerId, "orderType", "DINE_IN", "items",
                        new long[]{menu.get(0).get("itemID").asLong()}, "tableNumber", 3), String.class);
        long orderId = objectMapper.readTree(created.getBody()).get("orderId").asLong();
        http.exchange("/api/chef/orders/" + orderId + "/prepare", HttpMethod.PUT, null, String.class);
        http.exchange("/api/chef/orders/" + orderId + "/ready", HttpMethod.PUT, null, String.class);
        assertThat(http.postForEntity("/api/payments",
                Map.of("orderId", orderId, "method", "CASH", "cashReceived", 50.00), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(http.exchange("/api/orders/" + orderId, HttpMethod.DELETE, null, String.class)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(http.getForEntity("/api/payments/" + orderId + "/receipt", String.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void allowsOrderRequestsFromViteUsingEitherLoopbackHostname() {
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin("http://127.0.0.1:5173");
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> request = new HttpEntity<>(
                "{\"customerId\":1,\"orderType\":\"DINE_IN\",\"items\":[1]}", headers);

        ResponseEntity<String> response = http.postForEntity("/api/orders", request, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://127.0.0.1:5173");
        assertThat(response.getBody()).contains("tableNumber is required");
    }

    @Test
    void supportsTakeawayCardPaymentAndMasksCardNumberInReceipt() throws Exception {
        JsonNode menu = objectMapper.readTree(http.getForObject("/api/menu", String.class));
        long customerId = objectMapper.readTree(http.getForObject("/api/customers", String.class))
                .get(0).get("customerID").asLong();
        long itemId = menu.get(0).get("itemID").asLong();
        ResponseEntity<String> created = http.postForEntity("/api/orders",
                Map.of("customerId", customerId, "orderType", "TAKEAWAY", "items", new long[]{itemId},
                        "pickupTime", "18:30"), String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode order = objectMapper.readTree(created.getBody());
        long orderId = order.get("orderId").asLong();

        http.exchange("/api/chef/orders/" + orderId + "/prepare", HttpMethod.PUT, null, String.class);
        http.exchange("/api/chef/orders/" + orderId + "/ready", HttpMethod.PUT, null, String.class);
        ResponseEntity<String> payment = http.postForEntity("/api/payments",
                Map.of("orderId", orderId, "method", "CARD", "cardNumber", "4111111111111111"), String.class);
        assertThat(payment.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(payment.getBody()).contains("\"cardNumber\":\"****1111\"")
                .doesNotContain("4111111111111111");
    }
}

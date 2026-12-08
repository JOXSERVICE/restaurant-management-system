package com.restaurant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurant.dto.ApiDtos.AiActiveOrderContext;
import com.restaurant.dto.ApiDtos.AiCartItemContext;
import com.restaurant.dto.ApiDtos.AiChatHistoryMessage;
import com.restaurant.dto.ApiDtos.AiChatPageContext;
import com.restaurant.dto.ApiDtos.AiChatRequest;
import com.restaurant.dto.ApiDtos.AiChatResponse;
import com.restaurant.dto.ApiDtos.AiMenuItemContext;
import com.restaurant.service.AiChatService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import static org.assertj.core.api.Assertions.assertThat;

class AiChatServiceTest {
    private final AiChatService aiChatService = new AiChatService(
            null, new ObjectMapper(), "", "", "gemini-2.5-flash", "",
            "claude-haiku-4-5-20251001", "EGP",
            "http://localhost/gemini", "http://localhost/anthropic");

    @Test
    void fallbackUsesLiveCartAndMenuPrices() {
        AiChatPageContext context = new AiChatPageContext(
                List.of(new AiMenuItemContext("Margherita Pizza", new BigDecimal("125.50"), "Tomato and basil", true)),
                List.of(new AiCartItemContext("Margherita Pizza", 2, new BigDecimal("125.50"))),
                new BigDecimal("251.00"),
                "DINE_IN",
                null);

        AiChatResponse response = aiChatService.answer(new AiChatRequest("What is in my cart?", List.of(), context));

        assertThat(response.fallback()).isTrue();
        assertThat(response.reply()).contains("2 × Margherita Pizza", "251 EGP", "Dine in");
    }

    @Test
    void fallbackRespondsInArabicWithActiveOrderGuidance() {
        AiChatPageContext context = new AiChatPageContext(
                List.of(),
                List.of(),
                BigDecimal.ZERO,
                "TAKEAWAY",
                new AiActiveOrderContext(42L, "READY", "TAKEAWAY", new BigDecimal("80.00")));

        AiChatResponse response = aiChatService.answer(new AiChatRequest("ما حالة طلبي؟", List.of(), context));

        assertThat(response.reply()).contains("42", "جاهز", "الدفع");
    }

    @Test
    void fallbackUsesConversationHistoryForMoreRecommendations() {
        AiChatPageContext context = new AiChatPageContext(
                List.of(
                        new AiMenuItemContext("Margherita Pizza", new BigDecimal("125.00"), "Tomato and basil", true),
                        new AiMenuItemContext("Pepperoni Pizza", new BigDecimal("145.00"), "Pepperoni and mozzarella", true)),
                List.of(),
                BigDecimal.ZERO,
                "DINE_IN",
                null);
        List<AiChatHistoryMessage> history = List.of(
                new AiChatHistoryMessage("user", "Recommend a pizza"),
                new AiChatHistoryMessage("assistant", "Try Margherita Pizza."));

        AiChatResponse response = aiChatService.answer(new AiChatRequest("Anything else?", history, context));

        assertThat(response.reply()).contains("Pepperoni Pizza");
        assertThat(response.reply()).doesNotContain("Margherita Pizza");
    }

    @Test
    void fallbackRespondsNaturallyToArabicSmallTalk() {
        AiChatResponse response = aiChatService.answer(new AiChatRequest("انت عامل اي", List.of(), emptyContext()));

        assertThat(response.reply()).contains("أساعدك");
        assertThat(response.reply()).doesNotContain("مثلاً لدينا");
    }

    @Test
    void fallbackRespondsNaturallyToEnglishHowAreYou() {
        AiChatResponse response = aiChatService.answer(new AiChatRequest("how are you", List.of(), emptyContext()));

        assertThat(response.reply()).contains("order");
        assertThat(response.reply()).doesNotContain("For example,");
    }

    @Test
    void fallbackComparesCheapestAndMostExpensiveAvailableItems() {
        AiChatPageContext context = new AiChatPageContext(
                List.of(
                        new AiMenuItemContext("Soup", new BigDecimal("45.00"), "Tomato soup", true),
                        new AiMenuItemContext("Margherita Pizza", new BigDecimal("125.00"), "Tomato and basil", true),
                        new AiMenuItemContext("Steak", new BigDecimal("310.00"), "Grilled steak", true),
                        new AiMenuItemContext("Unavailable Special", new BigDecimal("1.00"), "Not currently served", false)),
                List.of(), BigDecimal.ZERO, "TAKEAWAY", null);

        AiChatResponse cheapest = aiChatService.answer(new AiChatRequest("What is the cheapest?", List.of(), context));
        AiChatResponse priciest = aiChatService.answer(new AiChatRequest("What is the most expensive?", List.of(), context));

        assertThat(cheapest.reply()).contains("Soup", "45 EGP").doesNotContain("Unavailable Special");
        assertThat(priciest.reply()).contains("Steak", "310 EGP").doesNotContain("Unavailable Special");
    }

    @Test
    void fallbackAcknowledgesGeneralConversationInsteadOfDumpingMenu() {
        AiChatResponse response = aiChatService.answer(
                new AiChatRequest("My day has been a bit of a circus", List.of(), emptyContext()));

        assertThat(response.reply()).contains("My day has been a bit of a circus");
        assertThat(response.reply()).doesNotContain("menu items", "For example,");
    }

    @Test
    void geminiIsTriedBeforeAnthropicAndAcceptsGoogleApiKeyAlias() throws Exception {
        AtomicInteger geminiCalls = new AtomicInteger();
        AtomicInteger anthropicCalls = new AtomicInteger();
        AtomicReference<String> geminiKey = new AtomicReference<>();
        HttpServer server = providerServer(geminiCalls, anthropicCalls, geminiKey, 200);
        try {
            AiChatService service = serviceWithProviders(
                    server, "", "google-key", "anthropic-key");

            AiChatResponse response = service.answer(new AiChatRequest("hi", List.of(), emptyContext()));

            assertThat(response.reply()).isEqualTo("Gemini response");
            assertThat(response.fallback()).isFalse();
            assertThat(geminiCalls).hasValue(1);
            assertThat(anthropicCalls).hasValue(0);
            assertThat(geminiKey.get()).isEqualTo("google-key");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void fallsBackToAnthropicWhenGeminiFails() throws Exception {
        AtomicInteger geminiCalls = new AtomicInteger();
        AtomicInteger anthropicCalls = new AtomicInteger();
        HttpServer server = providerServer(geminiCalls, anthropicCalls, new AtomicReference<>(), 503);
        try {
            AiChatService service = serviceWithProviders(server, "gemini-key", "", "anthropic-key");

            AiChatResponse response = service.answer(new AiChatRequest("how are you", List.of(), emptyContext()));

            assertThat(response.reply()).isEqualTo("Anthropic response");
            assertThat(response.fallback()).isFalse();
            assertThat(geminiCalls).hasValue(1);
            assertThat(anthropicCalls).hasValue(1);
        } finally {
            server.stop(0);
        }
    }

    private AiChatPageContext emptyContext() {
        return new AiChatPageContext(List.of(), List.of(), BigDecimal.ZERO, "DINE_IN", null);
    }

    private AiChatService serviceWithProviders(HttpServer server, String geminiKey, String googleKey,
                                               String anthropicKey) {
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        return new AiChatService(null, new ObjectMapper(), geminiKey, googleKey, "test-model",
                anthropicKey, "test-anthropic", "EGP", baseUrl + "/gemini", baseUrl + "/anthropic");
    }

    private HttpServer providerServer(AtomicInteger geminiCalls, AtomicInteger anthropicCalls,
                                      AtomicReference<String> geminiQuery, int geminiStatus) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/gemini/test-model:generateContent", exchange -> {
            geminiCalls.incrementAndGet();
            geminiQuery.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            respond(exchange, geminiStatus,
                    "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Gemini response\"}]}}]}");
        });
        server.createContext("/anthropic", exchange -> {
            anthropicCalls.incrementAndGet();
            respond(exchange, 200, "{\"content\":[{\"type\":\"text\",\"text\":\"Anthropic response\"}]}");
        });
        server.start();
        return server;
    }

    private void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        try (var output = exchange.getResponseBody()) {
            output.write(response);
        }
    }
}

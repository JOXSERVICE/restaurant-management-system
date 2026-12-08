package com.restaurant.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restaurant.dto.ApiDtos.AiChatResponse;
import com.restaurant.dto.ApiDtos.MenuItemResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AiChatService {
    private static final Logger log = LoggerFactory.getLogger(AiChatService.class);
    private final MenuService menuService;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final HttpClient httpClient;

    public AiChatService(MenuService menuService, ObjectMapper objectMapper,
                         @Value("${ANTHROPIC_API_KEY:}") String apiKey,
                         @Value("${ANTHROPIC_MODEL:claude-haiku-4-5-20251001}") String model) {
        this.menuService = menuService;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.model = model;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public AiChatResponse answer(String message) {
        List<MenuItemResponse> menu = menuService.displayMenu();
        if (apiKey == null || apiKey.isBlank()) return new AiChatResponse(fallback(message, menu), true);

        try {
            String menuContext = menu.stream().map(item ->
                    "%s | %s %s | %s".formatted(item.name(), item.price(),
                            System.getenv().getOrDefault("CURRENCY_CODE", "EGP"),
                            item.description() == null ? "" : item.description()))
                    .collect(Collectors.joining("\n"));
            String systemPrompt = """
                    You are the friendly Table & Thyme restaurant assistant. Answer briefly, using the customer's language.
                    Discuss only this restaurant and its menu. Do not invent dishes, prices, or promotions.
                    For allergy questions, share only the listed menu information and advise confirming with staff.
                    Current available menu:
                    """ + menuContext;
            String requestBody = objectMapper.writeValueAsString(Map.of(
                    "model", model,
                    "max_tokens", 600,
                    "system", systemPrompt,
                    "messages", List.of(Map.of("role", "user", "content", message))));
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.anthropic.com/v1/messages"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("AI provider returned HTTP status {}", response.statusCode());
                return new AiChatResponse(fallback(message, menu), true);
            }
            JsonNode content = objectMapper.readTree(response.body()).path("content");
            for (JsonNode block : content) {
                if ("text".equals(block.path("type").asText()) && !block.path("text").asText().isBlank()) {
                    return new AiChatResponse(block.path("text").asText(), false);
                }
            }
            log.warn("AI provider returned no text content");
            return new AiChatResponse(fallback(message, menu), true);
        } catch (IOException exception) {
            log.warn("Could not read AI provider response: {}", exception.getClass().getSimpleName());
            return new AiChatResponse(fallback(message, menu), true);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("AI provider request was interrupted");
            return new AiChatResponse(fallback(message, menu), true);
        }
    }

    private String fallback(String message, List<MenuItemResponse> menu) {
        String query = message.toLowerCase();
        List<MenuItemResponse> matches = menu.stream()
                .filter(item -> query.contains("vegetarian")
                        ? item.tags().contains(com.restaurant.domain.MenuItemTag.VEGETARIAN)
                        || item.name().toLowerCase().contains("margherita")
                        : query.contains("pizza")
                        ? item.name().toLowerCase().contains("pizza")
                        : true)
                .limit(3)
                .toList();
        if (matches.isEmpty()) {
            return "I couldn't find a matching available item right now. Please ask our staff for help.";
        }
        String suggestions = matches.stream().map(item -> "%s (%s %s)".formatted(
                item.name(), item.price(), System.getenv().getOrDefault("CURRENCY_CODE", "EGP")))
                .collect(Collectors.joining(", "));
        if (query.contains("how") || query.contains("order")) {
            return "Choose items from the menu, add them to your order, then select dine-in with a table number or takeaway with a pickup time. You can ask our staff if you need help.";
        }
        return "I can help with our menu. A few available choices are: " + suggestions + ". Tell me what you enjoy and I can narrow it down.";
    }
}

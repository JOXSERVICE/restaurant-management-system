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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiChatServiceTest {
    private final AiChatService aiChatService = new AiChatService(
            null, new ObjectMapper(), "", "test-model", "EGP");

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
}

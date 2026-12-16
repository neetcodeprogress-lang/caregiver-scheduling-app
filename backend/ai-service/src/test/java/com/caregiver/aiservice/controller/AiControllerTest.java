package com.caregiver.aiservice.controller;

import com.caregiver.aiservice.dto.CareLogSuggestion;
import com.caregiver.aiservice.dto.CareLogSuggestionsResponse;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.UnavailableException;
import com.caregiver.aiservice.service.CareLogSuggestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for AiController: fake HTTP requests with MockMvc, with the suggestion service replaced by a fake.
 * The X-User-* headers are set by hand here; in the running app the gateway adds them.
 */
@WebMvcTest(AiController.class)
class AiControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private CareLogSuggestionService careLogSuggestionService;

    @Test
    void carelogSuggestions_returnsTheSuggestions() throws Exception {
        // Arrange
        UserHeaders caregiver = new UserHeaders("kc-caregiver-1", "CAREGIVER", "caregiver@example.com");
        when(careLogSuggestionService.suggest(caregiver)).thenReturn(new CareLogSuggestionsResponse(
                List.of(new CareLogSuggestion("Offer water with meals", "HYDRATION", "Only 2 glasses logged most days")),
                12, 30));

        // Act + Assert
        mockMvc.perform(post("/api/ai/carelog-suggestions")
                        .header("X-User-Id", "kc-caregiver-1")
                        .header("X-User-Title", "CAREGIVER")
                        .header("X-User-Email", "caregiver@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions[0].title").value("Offer water with meals"))
                .andExpect(jsonPath("$.suggestions[0].category").value("HYDRATION"))
                .andExpect(jsonPath("$.logsUsed").value(12))
                .andExpect(jsonPath("$.days").value(30));

        verify(careLogSuggestionService).suggest(caregiver);
    }

    @Test
    void carelogSuggestions_withoutAUser_isRejected() throws Exception {
        // No X-User-Id means the gateway didn't see a logged-in user
        mockMvc.perform(post("/api/ai/carelog-suggestions"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(careLogSuggestionService);
    }

    @Test
    void carelogSuggestions_isPostOnly() throws Exception {
        // A GET could be repeated by the browser or a proxy, and every call costs money
        mockMvc.perform(get("/api/ai/carelog-suggestions").header("X-User-Id", "kc-caregiver-1"))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(careLogSuggestionService);
    }

    @Test
    void carelogSuggestions_whenClaudeIsDown_is503WithAMessage() throws Exception {
        // Arrange
        when(careLogSuggestionService.suggest(new UserHeaders("kc-caregiver-1", null, null)))
                .thenThrow(new UnavailableException("Claude is unavailable right now. Try again in a minute.",
                        new RuntimeException("529 overloaded")));

        // Act + Assert: the page gets the short message, not the internal error
        mockMvc.perform(post("/api/ai/carelog-suggestions").header("X-User-Id", "kc-caregiver-1"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string("Claude is unavailable right now. Try again in a minute."));
    }
}

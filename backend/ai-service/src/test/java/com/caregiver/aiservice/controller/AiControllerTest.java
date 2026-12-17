package com.caregiver.aiservice.controller;

import com.caregiver.aiservice.dto.CareLogAnswerResponse;
import com.caregiver.aiservice.dto.CareLogSuggestion;
import com.caregiver.aiservice.dto.CareLogSuggestionsResponse;
import com.caregiver.aiservice.dto.CoverageGap;
import com.caregiver.aiservice.dto.ShiftSuggestion;
import com.caregiver.aiservice.dto.ShiftSuggestionsResponse;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.ForbiddenException;
import com.caregiver.aiservice.exceptions.InvalidRequestException;
import com.caregiver.aiservice.exceptions.UnavailableException;
import com.caregiver.aiservice.service.CareLogAiService;
import com.caregiver.aiservice.service.ShiftSuggestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalTime;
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
    @MockitoBean private CareLogAiService careLogAiService;
    @MockitoBean private ShiftSuggestionService shiftSuggestionService;

    @Test
    void carelogSuggestions_returnsTheSuggestions() throws Exception {
        // Arrange
        UserHeaders caregiver = new UserHeaders("kc-caregiver-1", "CAREGIVER", "caregiver@example.com");
        when(careLogAiService.suggest(caregiver)).thenReturn(new CareLogSuggestionsResponse(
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

        verify(careLogAiService).suggest(caregiver);
    }

    @Test
    void carelogSuggestions_withoutAUser_isRejected() throws Exception {
        // No X-User-Id means the gateway didn't see a logged-in user
        mockMvc.perform(post("/api/ai/carelog-suggestions"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(careLogAiService);
    }

    @Test
    void carelogSuggestions_isPostOnly() throws Exception {
        // A GET could be repeated by the browser or a proxy, and every call costs money
        mockMvc.perform(get("/api/ai/carelog-suggestions").header("X-User-Id", "kc-caregiver-1"))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(careLogAiService);
    }

    @Test
    void carelogSuggestions_whenClaudeIsDown_is503WithAMessage() throws Exception {
        // Arrange
        when(careLogAiService.suggest(new UserHeaders("kc-caregiver-1", null, null)))
                .thenThrow(new UnavailableException("Claude is unavailable right now. Try again in a minute.",
                        new RuntimeException("529 overloaded")));

        // Act + Assert: the page gets the short message, not the internal error
        mockMvc.perform(post("/api/ai/carelog-suggestions").header("X-User-Id", "kc-caregiver-1"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string("Claude is unavailable right now. Try again in a minute."));
    }

    @Test
    void carelogQuestion_returnsTheAnswer() throws Exception {
        // Arrange
        UserHeaders caregiver = new UserHeaders("kc-caregiver-1", "CAREGIVER", null);
        when(careLogAiService.answer("How is she sleeping?", caregiver))
                .thenReturn(new CareLogAnswerResponse("Better after walks.", 8, 30));

        // Act + Assert
        mockMvc.perform(post("/api/ai/carelog-question")
                        .header("X-User-Id", "kc-caregiver-1")
                        .header("X-User-Title", "CAREGIVER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How is she sleeping?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Better after walks."))
                .andExpect(jsonPath("$.logsUsed").value(8))
                .andExpect(jsonPath("$.days").value(30));
    }

    @Test
    void carelogQuestion_withABadQuestion_is400WithAMessage() throws Exception {
        // Arrange
        when(careLogAiService.answer("", new UserHeaders("kc-caregiver-1", null, null)))
                .thenThrow(new InvalidRequestException("Type a question first."));

        // Act + Assert
        mockMvc.perform(post("/api/ai/carelog-question")
                        .header("X-User-Id", "kc-caregiver-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Type a question first."));
    }

    @Test
    void carelogQuestion_isPostOnly() throws Exception {
        mockMvc.perform(get("/api/ai/carelog-question").header("X-User-Id", "kc-caregiver-1"))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(careLogAiService);
    }

    @Test
    void shiftSuggestions_returnsShiftsTheManagerCanCreate() throws Exception {
        // Arrange
        UserHeaders manager = new UserHeaders("kc-manager", "MANAGER", null);
        LocalDate monday = LocalDate.parse("2026-12-21");
        when(shiftSuggestionService.suggest(monday, manager)).thenReturn(new ShiftSuggestionsResponse(monday,
                List.of(new ShiftSuggestion(2, "kc-2", "c2@example.com", monday,
                        LocalTime.parse("13:00"), LocalTime.parse("17:00"), "Covers Monday afternoon")),
                List.of(new CoverageGap(monday, LocalTime.parse("08:00"), LocalTime.parse("09:00"))), 1, null));

        // Act + Assert: times as HH:mm, the format POST /api/schedule/shift takes
        mockMvc.perform(post("/api/ai/shift-suggestions")
                        .header("X-User-Id", "kc-manager")
                        .header("X-User-Title", "MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weekStart\":\"2026-12-21\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekStart").value("2026-12-21"))
                .andExpect(jsonPath("$.shifts[0].userId").value(2))
                .andExpect(jsonPath("$.shifts[0].keycloakId").value("kc-2"))
                .andExpect(jsonPath("$.shifts[0].date").value("2026-12-21"))
                .andExpect(jsonPath("$.shifts[0].start").value("13:00"))
                .andExpect(jsonPath("$.shifts[0].end").value("17:00"))
                .andExpect(jsonPath("$.gaps[0].date").value("2026-12-21"))
                .andExpect(jsonPath("$.gaps[0].start").value("08:00"))
                .andExpect(jsonPath("$.gaps[0].end").value("09:00"))
                .andExpect(jsonPath("$.skipped").value(1));
    }

    @Test
    void shiftSuggestions_forACaregiver_is403WithAMessage() throws Exception {
        // Arrange
        when(shiftSuggestionService.suggest(LocalDate.parse("2026-12-21"), new UserHeaders("kc-2", "CAREGIVER", null)))
                .thenThrow(new ForbiddenException("Only managers can get schedule suggestions."));

        // Act + Assert
        mockMvc.perform(post("/api/ai/shift-suggestions")
                        .header("X-User-Id", "kc-2")
                        .header("X-User-Title", "CAREGIVER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"weekStart\":\"2026-12-21\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Only managers can get schedule suggestions."));
    }

    @Test
    void shiftSuggestions_isPostOnly() throws Exception {
        mockMvc.perform(get("/api/ai/shift-suggestions").header("X-User-Id", "kc-manager"))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(shiftSuggestionService);
    }
}

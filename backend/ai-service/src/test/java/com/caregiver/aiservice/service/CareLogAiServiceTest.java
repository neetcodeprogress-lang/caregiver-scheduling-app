package com.caregiver.aiservice.service;

import com.caregiver.aiservice.client.CareLogClient;
import com.caregiver.aiservice.client.ClaudeCareLogClient;
import com.caregiver.aiservice.dto.CareLogAnswerResponse;
import com.caregiver.aiservice.dto.CareLogEntry;
import com.caregiver.aiservice.dto.CareLogSuggestion;
import com.caregiver.aiservice.dto.CareLogSuggestionsResponse;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.InvalidRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests for CareLogAiService, with carelog-service and Claude replaced by fakes. */
@ExtendWith(MockitoExtension.class)
class CareLogAiServiceTest {

    private static final UserHeaders CAREGIVER = new UserHeaders("kc-caregiver-1", "CAREGIVER", null);

    @Mock private CareLogClient careLogClient;
    @Mock private ClaudeCareLogClient claudeClient;
    private CareLogAiService service;

    @BeforeEach
    void setUp() {
        // 30 days, at most 3 logs (small so the cap is easy to test)
        service = new CareLogAiService(careLogClient, claudeClient, 30, 3);
    }

    @Test
    void suggest_sendsTheRecentLogsToClaude() {
        // Arrange
        List<CareLogEntry> logs = List.of(
                new CareLogEntry("FOOD", "Ate all of the soup", Instant.parse("2026-12-15T12:00:00Z")),
                new CareLogEntry("SLEEP", "Napped 2 hours", Instant.parse("2026-12-14T15:00:00Z")));
        List<CareLogSuggestion> suggestions = List.of(new CareLogSuggestion("More soup", "FOOD", "Soup is eaten fully"));
        when(careLogClient.getRecentLogs(30, CAREGIVER)).thenReturn(logs);
        when(claudeClient.suggestFromCareLogs(logs)).thenReturn(suggestions);

        // Act
        CareLogSuggestionsResponse result = service.suggest(CAREGIVER);

        // Assert
        assertEquals(new CareLogSuggestionsResponse(suggestions, 2, 30), result);
    }

    @Test
    void suggest_withNoRecentLogs_doesNotCallClaude() {
        // Arrange
        when(careLogClient.getRecentLogs(30, CAREGIVER)).thenReturn(List.of());

        // Act
        CareLogSuggestionsResponse result = service.suggest(CAREGIVER);

        // Assert: nothing to base suggestions on, so no paid API call
        assertEquals(new CareLogSuggestionsResponse(List.of(), 0, 30), result);
        verifyNoInteractions(claudeClient);
    }

    @Test
    void suggest_sendsAtMostMaxLogs_keepingTheNewest() {
        // Arrange: 5 logs, newest first (as carelog-service returns them)
        List<CareLogEntry> logs = IntStream.range(0, 5)
                .mapToObj(i -> new CareLogEntry("FOOD", "log " + i, Instant.parse("2026-12-15T12:00:00Z").minusSeconds(3600L * i)))
                .toList();
        when(careLogClient.getRecentLogs(30, CAREGIVER)).thenReturn(logs);
        when(claudeClient.suggestFromCareLogs(logs.subList(0, 3))).thenReturn(List.of());

        // Act
        CareLogSuggestionsResponse result = service.suggest(CAREGIVER);

        // Assert
        verify(claudeClient).suggestFromCareLogs(logs.subList(0, 3));
        assertEquals(3, result.logsUsed());
    }

    @Test
    void answer_sendsTheQuestionAndTheRecentLogsToClaude() {
        // Arrange
        List<CareLogEntry> logs = List.of(new CareLogEntry("SLEEP", "Up at 3am", Instant.parse("2026-12-15T09:00:00Z")));
        when(careLogClient.getRecentLogs(30, CAREGIVER)).thenReturn(logs);
        when(claudeClient.answerQuestion(logs, "How is she sleeping?")).thenReturn("She woke up at 3am on Dec 15.");

        // Act
        CareLogAnswerResponse result = service.answer("How is she sleeping?", CAREGIVER);

        // Assert
        assertEquals(new CareLogAnswerResponse("She woke up at 3am on Dec 15.", 1, 30), result);
    }

    @Test
    void answer_withNoRecentLogs_doesNotCallClaude() {
        // Arrange
        when(careLogClient.getRecentLogs(30, CAREGIVER)).thenReturn(List.of());

        // Act
        CareLogAnswerResponse result = service.answer("How is she sleeping?", CAREGIVER);

        // Assert
        assertEquals(new CareLogAnswerResponse(null, 0, 30), result);
        verifyNoInteractions(claudeClient);
    }

    @Test
    void answer_rejectsEmptyOrTooLongQuestions_beforeLoadingAnything() {
        // Act + Assert
        assertEquals("Type a question first.",
                assertThrows(InvalidRequestException.class, () -> service.answer("   ", CAREGIVER)).getMessage());
        assertEquals("Type a question first.",
                assertThrows(InvalidRequestException.class, () -> service.answer(null, CAREGIVER)).getMessage());
        assertEquals("Keep the question under 500 characters.",
                assertThrows(InvalidRequestException.class, () -> service.answer("x".repeat(501), CAREGIVER)).getMessage());
        verifyNoInteractions(careLogClient, claudeClient);
    }
}

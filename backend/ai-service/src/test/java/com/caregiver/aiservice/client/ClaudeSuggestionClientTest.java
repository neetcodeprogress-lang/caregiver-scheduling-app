package com.caregiver.aiservice.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import com.caregiver.aiservice.dto.CareLogEntry;
import com.caregiver.aiservice.dto.CareLogSuggestions;
import com.caregiver.aiservice.exceptions.UnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Tests for the parts of ClaudeSuggestionClient that don't call the real API (which costs money). */
class ClaudeSuggestionClientTest {

    @Test
    void buildUserMessage_listsTheLogsOldestFirst_insideCareLogTags() {
        // Arrange: newest first, as carelog-service returns them
        List<CareLogEntry> logs = List.of(
                new CareLogEntry("FOOD", "Ate all of the soup", Instant.parse("2026-12-15T12:05:00Z")),
                new CareLogEntry("SLEEP", "Napped\n2 hours", Instant.parse("2026-12-14T15:00:00Z")));

        // Act
        String message = ClaudeSuggestionClient.buildUserMessage(logs);

        // Assert
        assertEquals("""
                Care logs from the last few weeks, oldest first:
                <care_logs>
                2026-12-14 15:00 UTC | SLEEP | Napped 2 hours
                2026-12-15 12:05 UTC | FOOD | Ate all of the soup
                </care_logs>""", message);
    }

    @Test
    void buildUserMessage_shortensVeryLongDescriptions() {
        // Arrange
        String longText = "x".repeat(2000);

        // Act
        String message = ClaudeSuggestionClient.buildUserMessage(
                List.of(new CareLogEntry("OTHER", longText, Instant.parse("2026-12-15T12:00:00Z"))));

        // Assert
        assertTrue(message.contains("x".repeat(ClaudeSuggestionClient.MAX_DESCRIPTION_LENGTH) + "..."));
        assertTrue(!message.contains("x".repeat(ClaudeSuggestionClient.MAX_DESCRIPTION_LENGTH + 1)));
    }

    @Test
    void suggestFromCareLogs_sendsTheRequest_andTurnsApiErrorsInto503s() {
        // Arrange: a fake client whose create() fails like a network error would
        AnthropicClient anthropic = mock(AnthropicClient.class, RETURNS_DEEP_STUBS);
        when(anthropic.beta().messages().create(any(StructuredMessageCreateParams.class)))
                .thenThrow(new AnthropicIoException("connection reset"));
        ClaudeSuggestionClient client = new ClaudeSuggestionClient(anthropic, "test-key", "claude-opus-5-5");

        // Act: building the request also has the SDK check the JSON schema made from CareLogSuggestions
        UnavailableException e = assertThrows(UnavailableException.class, () -> client.suggestFromCareLogs(
                List.of(new CareLogEntry("FOOD", "Toast", Instant.parse("2026-12-15T12:00:00Z")))));

        // Assert: the user sees a short message; the request had the model and the fallback setting
        assertEquals("Claude is unavailable right now. Try again in a minute.", e.getMessage());
        ArgumentCaptor<StructuredMessageCreateParams<CareLogSuggestions>> sent =
                ArgumentCaptor.forClass(StructuredMessageCreateParams.class);
        verify(anthropic.beta().messages()).create(sent.capture());
        assertEquals("claude-opus-5-5", sent.getValue().model().asString());
        assertTrue(sent.getValue().fallbacks().isPresent());
        assertEquals(CareLogSuggestions.class, sent.getValue().outputType());
    }

    @Test
    void suggestFromCareLogs_withoutAnApiKey_failsWithoutCallingClaude() {
        // Arrange
        AnthropicClient anthropic = mock(AnthropicClient.class);
        ClaudeSuggestionClient client = new ClaudeSuggestionClient(anthropic, "", "claude-opus-5-5");

        // Act + Assert
        UnavailableException e = assertThrows(UnavailableException.class, () -> client.suggestFromCareLogs(
                List.of(new CareLogEntry("FOOD", "Toast", Instant.parse("2026-12-15T12:00:00Z")))));
        assertEquals("AI suggestions aren't set up: ANTHROPIC_API_KEY is missing.", e.getMessage());
        verifyNoInteractions(anthropic);
    }
}

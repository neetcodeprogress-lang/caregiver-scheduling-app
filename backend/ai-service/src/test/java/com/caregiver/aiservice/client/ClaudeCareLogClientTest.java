package com.caregiver.aiservice.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import com.caregiver.aiservice.dto.CareLogEntry;
import com.caregiver.aiservice.dto.CareLogSuggestions;
import com.caregiver.aiservice.exceptions.UnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.ZoneId;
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

/** Tests for the parts of ClaudeCareLogClient that don't call the real API (which costs money). */
class ClaudeCareLogClientTest {

    private static final ZoneId CENTRAL = ZoneId.of("America/Chicago");
    private static final Instant NOW = Instant.parse("2026-12-16T17:30:00Z");
    private static final List<CareLogEntry> ONE_LOG =
            List.of(new CareLogEntry("FOOD", "Toast", Instant.parse("2026-12-15T12:00:00Z")));

    @Test
    void buildCareLogText_listsTheLogsOldestFirst_inCentralTime() {
        // Arrange: newest first, as carelog-service returns them
        List<CareLogEntry> logs = List.of(
                new CareLogEntry("FOOD", "Ate all of the soup", Instant.parse("2026-12-15T12:05:00Z")),
                new CareLogEntry("SLEEP", "Napped\n2 hours", Instant.parse("2026-12-14T15:00:00Z")));

        // Act
        String message = ClaudeCareLogClient.buildCareLogText(logs, NOW, CENTRAL);

        // Assert: 15:00 UTC is 9am in Chicago in winter, with the weekday so Claude can spot weekly patterns
        assertEquals("""
                It is now Wed 2026-12-16 11:30 CST.
                Care logs from the last few weeks, oldest first:
                <care_logs>
                Mon 2026-12-14 09:00 CST | SLEEP | Napped 2 hours
                Tue 2026-12-15 06:05 CST | FOOD | Ate all of the soup
                </care_logs>""", message);
    }

    @Test
    void buildCareLogText_followsDaylightSavingTime() {
        // Act
        String message = ClaudeCareLogClient.buildCareLogText(
                List.of(new CareLogEntry("FOOD", "Lunch", Instant.parse("2026-07-01T20:00:00Z"))), NOW, CENTRAL);

        // Assert: in summer Chicago is UTC-5
        assertTrue(message.contains("Wed 2026-07-01 15:00 CDT | FOOD | Lunch"));
    }

    @Test
    void buildCareLogText_shortensVeryLongDescriptions() {
        // Arrange
        String longText = "x".repeat(2000);

        // Act
        String message = ClaudeCareLogClient.buildCareLogText(
                List.of(new CareLogEntry("OTHER", longText, Instant.parse("2026-12-15T12:00:00Z"))), NOW, CENTRAL);

        // Assert
        assertTrue(message.contains("x".repeat(ClaudeCareLogClient.MAX_DESCRIPTION_LENGTH) + "..."));
        assertTrue(!message.contains("x".repeat(ClaudeCareLogClient.MAX_DESCRIPTION_LENGTH + 1)));
    }

    @Test
    void buildQuestionText_putsTheQuestionAfterTheLogs_inQuestionTags() {
        // Act
        String message = ClaudeCareLogClient.buildQuestionText(ONE_LOG, "  Why is she up at night?\n", NOW, CENTRAL);

        // Assert
        assertTrue(message.startsWith("It is now Wed 2026-12-16 11:30 CST."));
        assertTrue(message.endsWith("</care_logs>\n\n<question>\nWhy is she up at night?\n</question>"));
    }

    @Test
    void suggestFromCareLogs_sendsTheRequest_andTurnsApiErrorsInto503s() {
        // Arrange: a fake client whose create() fails like a network error would
        AnthropicClient anthropic = mock(AnthropicClient.class, RETURNS_DEEP_STUBS);
        when(anthropic.beta().messages().create(any(StructuredMessageCreateParams.class)))
                .thenThrow(new AnthropicIoException("connection reset"));

        // Act: building the request also has the SDK check the JSON schema made from CareLogSuggestions
        UnavailableException e = assertThrows(UnavailableException.class, () -> client(anthropic, "test-key").suggestFromCareLogs(ONE_LOG));

        // Assert: the user sees a short message; the request had the model and the fallback setting
        assertEquals("Claude is unavailable right now. Try again in a minute.", e.getMessage());
        ArgumentCaptor<StructuredMessageCreateParams<CareLogSuggestions>> sent =
                ArgumentCaptor.forClass(StructuredMessageCreateParams.class);
        verify(anthropic.beta().messages()).create(sent.capture());
        assertEquals("claude-sonnet-5-5", sent.getValue().model().asString());
        assertTrue(sent.getValue().fallbacks().isPresent());
        assertEquals(CareLogSuggestions.class, sent.getValue().outputType());
    }

    @Test
    void answerQuestion_sendsTheQuestion_andTurnsApiErrorsInto503s() {
        // Arrange
        AnthropicClient anthropic = mock(AnthropicClient.class, RETURNS_DEEP_STUBS);
        when(anthropic.beta().messages().create(any(MessageCreateParams.class)))
                .thenThrow(new AnthropicIoException("connection reset"));

        // Act
        UnavailableException e = assertThrows(UnavailableException.class,
                () -> client(anthropic, "test-key").answerQuestion(ONE_LOG, "Did she eat breakfast?"));

        // Assert
        assertEquals("Claude is unavailable right now. Try again in a minute.", e.getMessage());
        ArgumentCaptor<MessageCreateParams> sent = ArgumentCaptor.forClass(MessageCreateParams.class);
        verify(anthropic.beta().messages()).create(sent.capture());
        assertEquals("claude-sonnet-5-5", sent.getValue().model().asString());
        assertEquals(ClaudeCareLogClient.QUESTION_SYSTEM_PROMPT, sent.getValue().system().orElseThrow().asString());
        assertTrue(sent.getValue().fallbacks().isPresent());
        assertTrue(sent.getValue().messages().getFirst().content().orElseThrow().asString().contains("<question>\nDid she eat breakfast?\n</question>"));
    }

    @Test
    void withoutAnApiKey_bothCallsFailWithoutCallingClaude() {
        // Arrange
        AnthropicClient anthropic = mock(AnthropicClient.class);
        ClaudeCareLogClient client = client(anthropic, "");

        // Act + Assert
        UnavailableException suggest = assertThrows(UnavailableException.class, () -> client.suggestFromCareLogs(ONE_LOG));
        UnavailableException answer = assertThrows(UnavailableException.class, () -> client.answerQuestion(ONE_LOG, "Hi?"));
        assertEquals("AI features aren't set up: ANTHROPIC_API_KEY is missing.", suggest.getMessage());
        assertEquals(suggest.getMessage(), answer.getMessage());
        verifyNoInteractions(anthropic);
    }

    private static ClaudeCareLogClient client(AnthropicClient anthropic, String apiKey) {
        return new ClaudeCareLogClient(anthropic, apiKey, "claude-sonnet-5-5", "America/Chicago");
    }
}

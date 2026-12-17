package com.caregiver.aiservice.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import com.caregiver.aiservice.client.ClaudeScheduleClient.WeekToPlan;
import com.caregiver.aiservice.dto.AvailabilitySlot;
import com.caregiver.aiservice.dto.ScheduledShift;
import com.caregiver.aiservice.dto.ShiftPlan;
import com.caregiver.aiservice.exceptions.UnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Tests for the parts of ClaudeScheduleClient that don't call the real API (which costs money). */
class ClaudeScheduleClientTest {

    private static final WeekToPlan WEEK = new WeekToPlan(
            ZonedDateTime.parse("2026-12-16T12:00:00-06:00[America/Chicago]"),
            LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-27"), LocalTime.parse("08:00"), LocalTime.parse("20:00"),
            Map.of(
                    4, List.of(new AvailabilitySlot("kc-4", DayOfWeek.SATURDAY, LocalTime.parse("09:00"), LocalTime.parse("17:00")),
                            new AvailabilitySlot("kc-4", DayOfWeek.MONDAY, LocalTime.parse("13:00"), LocalTime.parse("21:00"))),
                    2, List.of(new AvailabilitySlot("kc-2", DayOfWeek.MONDAY, LocalTime.parse("09:00"), LocalTime.parse("17:00")))),
            Map.of(2, List.of(new ScheduledShift(2, "kc-2", LocalDate.parse("2026-12-21"), LocalTime.parse("10:00"), LocalTime.parse("12:00")))));

    @Test
    void buildWeekText_listsEachDay_withWhoIsAvailable_andWhatIsScheduled() {
        assertEquals("""
                It is now Wed 2026-12-16 12:00 CST.
                Coverage hours: a caregiver on duty every day from 08:00 to 20:00.

                Days to plan, with each caregiver's availability that day and the shifts already scheduled:
                <days>
                Mon 2026-12-21: available caregiver 2 09:00-17:00, caregiver 4 13:00-21:00; already scheduled caregiver 2 10:00-12:00
                Tue 2026-12-22: available nobody
                Wed 2026-12-23: available nobody
                Thu 2026-12-24: available nobody
                Fri 2026-12-25: available nobody
                Sat 2026-12-26: available caregiver 4 09:00-17:00
                Sun 2026-12-27: available nobody
                </days>""", ClaudeScheduleClient.buildWeekText(WEEK));
    }

    @Test
    void buildWeekText_onlyListsTheDaysToPlan() {
        WeekToPlan fromSaturday = new WeekToPlan(WEEK.now(), LocalDate.parse("2026-12-26"), WEEK.lastDay(),
                WEEK.coverageStart(), WEEK.coverageEnd(), WEEK.availability(), WEEK.scheduled());

        String text = ClaudeScheduleClient.buildWeekText(fromSaturday);

        assertTrue(text.contains("<days>\nSat 2026-12-26: available caregiver 4 09:00-17:00\nSun 2026-12-27: available nobody\n</days>"));
    }

    @Test
    void planWeek_sendsTheRequest_andTurnsApiErrorsInto503s() {
        // Arrange
        AnthropicClient anthropic = mock(AnthropicClient.class, RETURNS_DEEP_STUBS);
        when(anthropic.beta().messages().create(any(StructuredMessageCreateParams.class)))
                .thenThrow(new AnthropicIoException("connection reset"));
        ClaudeScheduleClient client = new ClaudeScheduleClient(anthropic, "test-key", "claude-sonnet-5-5");

        // Act: building the request also has the SDK check the JSON schema made from ShiftPlan
        UnavailableException e = assertThrows(UnavailableException.class, () -> client.planWeek(WEEK));

        // Assert
        assertEquals("Claude is unavailable right now. Try again in a minute.", e.getMessage());
        ArgumentCaptor<StructuredMessageCreateParams<ShiftPlan>> sent = ArgumentCaptor.forClass(StructuredMessageCreateParams.class);
        verify(anthropic.beta().messages()).create(sent.capture());
        assertEquals("claude-sonnet-5-5", sent.getValue().model().asString());
        assertTrue(sent.getValue().fallbacks().isPresent());
        assertEquals(ShiftPlan.class, sent.getValue().outputType());
    }

    @Test
    void planWeek_withoutAnApiKey_failsWithoutCallingClaude() {
        AnthropicClient anthropic = mock(AnthropicClient.class);
        ClaudeScheduleClient client = new ClaudeScheduleClient(anthropic, "", "claude-sonnet-5-5");

        UnavailableException e = assertThrows(UnavailableException.class, () -> client.planWeek(WEEK));

        assertEquals("AI features aren't set up: ANTHROPIC_API_KEY is missing.", e.getMessage());
        verifyNoInteractions(anthropic);
    }
}

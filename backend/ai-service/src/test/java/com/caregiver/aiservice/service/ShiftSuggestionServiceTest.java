package com.caregiver.aiservice.service;

import com.caregiver.aiservice.client.ClaudeScheduleClient;
import com.caregiver.aiservice.client.ClaudeScheduleClient.WeekToPlan;
import com.caregiver.aiservice.client.ScheduleClient;
import com.caregiver.aiservice.client.UserClient;
import com.caregiver.aiservice.dto.AvailabilitySlot;
import com.caregiver.aiservice.dto.Caregiver;
import com.caregiver.aiservice.dto.CoverageGap;
import com.caregiver.aiservice.dto.PlannedShift;
import com.caregiver.aiservice.dto.ScheduledShift;
import com.caregiver.aiservice.dto.ShiftPlan;
import com.caregiver.aiservice.dto.ShiftSuggestion;
import com.caregiver.aiservice.dto.ShiftSuggestionsResponse;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.ForbiddenException;
import com.caregiver.aiservice.exceptions.InvalidRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests for ShiftSuggestionService, with the other services and Claude replaced by fakes. */
@ExtendWith(MockitoExtension.class)
class ShiftSuggestionServiceTest {

    private static final UserHeaders MANAGER = new UserHeaders("kc-manager", "MANAGER", null);
    // Wednesday 2026-12-16, noon in Chicago
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-16T18:00:00Z"), ZoneId.of("America/Chicago"));
    private static final LocalDate NEXT_MONDAY = LocalDate.parse("2026-12-21");

    @Mock private UserClient userClient;
    @Mock private ScheduleClient scheduleClient;
    @Mock private ClaudeScheduleClient claudeClient;
    private ShiftSuggestionService service;

    @BeforeEach
    void setUp() {
        service = new ShiftSuggestionService(userClient, scheduleClient, claudeClient, CLOCK, "08:00", "20:00");
    }

    /** Caregiver 2 is free Mondays 9-17 and already works next Monday 10-12; caregiver 4 is free Tuesdays 14-22. */
    private void givenTheTeam() {
        when(userClient.getCaregivers(MANAGER)).thenReturn(List.of(
                new Caregiver(2, "kc-2", "c2@example.com", "CAREGIVER"),
                new Caregiver(4, "kc-4", "c4@example.com", "CAREGIVER")));
        when(scheduleClient.getAllAvailability(MANAGER)).thenReturn(List.of(
                new AvailabilitySlot("kc-2", DayOfWeek.MONDAY, time("09:00"), time("17:00")),
                new AvailabilitySlot("kc-4", DayOfWeek.TUESDAY, time("14:00"), time("22:00")),
                new AvailabilitySlot("kc-not-in-user-service", DayOfWeek.MONDAY, time("08:00"), time("20:00"))));
        when(scheduleClient.getAllShifts(MANAGER)).thenReturn(List.of(
                new ScheduledShift(2, "kc-2", NEXT_MONDAY, time("10:00"), time("12:00")),
                new ScheduledShift(2, "kc-2", LocalDate.parse("2026-12-14"), time("09:00"), time("17:00"))));
    }

    @Test
    void suggest_givesClaudeTheWeek_startingOnMonday_withOnlyThatWeeksShifts() {
        // Arrange
        givenTheTeam();
        when(claudeClient.planWeek(any())).thenReturn(new ShiftPlan(List.of()));

        // Act: any day of the week works
        ShiftSuggestionsResponse result = service.suggest(LocalDate.parse("2026-12-24"), MANAGER);

        // Assert
        ArgumentCaptor<WeekToPlan> week = ArgumentCaptor.forClass(WeekToPlan.class);
        verify(claudeClient).planWeek(week.capture());
        assertEquals(NEXT_MONDAY, week.getValue().firstDay());
        assertEquals(LocalDate.parse("2026-12-27"), week.getValue().lastDay());
        assertEquals(time("08:00"), week.getValue().coverageStart());
        assertEquals(time("20:00"), week.getValue().coverageEnd());
        assertEquals(List.of(2, 4), week.getValue().availability().keySet().stream().sorted().toList(),
                "availability of someone who isn't in user-service is left out");
        assertEquals(Map.of(2, List.of(new ScheduledShift(2, "kc-2", NEXT_MONDAY, time("10:00"), time("12:00")))),
                week.getValue().scheduled(), "only shifts in the planned week");
        assertEquals(NEXT_MONDAY, result.weekStart());
    }

    @Test
    void suggest_keepsOnlyShiftsThatFollowTheRules() {
        // Arrange
        givenTheTeam();
        when(claudeClient.planWeek(any())).thenReturn(new ShiftPlan(List.of(
                new PlannedShift(4, "2026-12-22", "14:00", "20:00", "Covers Tuesday afternoon"),     // ok
                new PlannedShift(2, "2026-12-21", "13:00", "17:00", "Covers Monday afternoon"),      // ok
                new PlannedShift(2, "2026-12-21", "07:00", "10:00", "Too early"),                     // outside availability
                new PlannedShift(2, "2026-12-21", "11:00", "13:00", "Overlaps"),                      // overlaps the 10-12 shift
                new PlannedShift(99, "2026-12-21", "09:00", "12:00", "Who?"),                         // unknown caregiver
                new PlannedShift(4, "2026-12-29", "14:00", "20:00", "Next week"),                     // not in this week
                new PlannedShift(4, "2026-12-22", "2pm", "8pm", "Bad times"),                         // not HH:mm
                new PlannedShift(4, "2026-12-22", "15:00", "18:00", "Twice"),                         // overlaps the first one
                new PlannedShift(2, "2026-12-21", "16:00", "16:00", "Empty"))));                      // ends when it starts

        // Act
        ShiftSuggestionsResponse result = service.suggest(NEXT_MONDAY, MANAGER);

        // Assert: the two good ones, sorted by date, with what the page needs to create them
        assertEquals(List.of(
                new ShiftSuggestion(2, "kc-2", "c2@example.com", NEXT_MONDAY, time("13:00"), time("17:00"), "Covers Monday afternoon"),
                new ShiftSuggestion(4, "kc-4", "c4@example.com", LocalDate.parse("2026-12-22"), time("14:00"), time("20:00"), "Covers Tuesday afternoon")),
                result.shifts());
        assertEquals(7, result.skipped());
        // Gaps, counting the existing 10-12 shift and the two accepted suggestions
        assertEquals(List.of(
                new CoverageGap(NEXT_MONDAY, time("08:00"), time("10:00")),
                new CoverageGap(NEXT_MONDAY, time("12:00"), time("13:00")),
                new CoverageGap(NEXT_MONDAY, time("17:00"), time("20:00")),
                new CoverageGap(LocalDate.parse("2026-12-22"), time("08:00"), time("14:00")),
                new CoverageGap(LocalDate.parse("2026-12-23"), time("08:00"), time("20:00")),
                new CoverageGap(LocalDate.parse("2026-12-24"), time("08:00"), time("20:00")),
                new CoverageGap(LocalDate.parse("2026-12-25"), time("08:00"), time("20:00")),
                new CoverageGap(LocalDate.parse("2026-12-26"), time("08:00"), time("20:00")),
                new CoverageGap(LocalDate.parse("2026-12-27"), time("08:00"), time("20:00"))),
                result.gaps());
        assertEquals(null, result.message());
    }

    @Test
    void suggest_forThisWeek_leavesOutDaysBeforeToday() {
        // Arrange: this week started Monday 2026-12-14; today is Wednesday 2026-12-16
        givenTheTeam();
        when(claudeClient.planWeek(any())).thenReturn(new ShiftPlan(List.of(
                new PlannedShift(4, "2026-12-15", "14:00", "20:00", "Yesterday"))));

        // Act
        ShiftSuggestionsResponse result = service.suggest(LocalDate.parse("2026-12-16"), MANAGER);

        // Assert: Claude is only asked about today onward, and a shift before today is left out anyway
        ArgumentCaptor<WeekToPlan> week = ArgumentCaptor.forClass(WeekToPlan.class);
        verify(claudeClient).planWeek(week.capture());
        assertEquals(LocalDate.parse("2026-12-16"), week.getValue().firstDay());
        assertEquals(LocalDate.parse("2026-12-14"), result.weekStart());
        assertEquals(LocalDate.parse("2026-12-16"), result.gaps().getFirst().date());
        assertEquals(List.of(), result.shifts());
        assertEquals(1, result.skipped());
    }

    @Test
    void suggest_withNoAvailability_doesNotCallClaude() {
        // Arrange
        when(userClient.getCaregivers(MANAGER)).thenReturn(List.of(new Caregiver(2, "kc-2", "c2@example.com", "CAREGIVER")));
        when(scheduleClient.getAllAvailability(MANAGER)).thenReturn(List.of());
        when(scheduleClient.getAllShifts(MANAGER)).thenReturn(List.of());

        // Act
        ShiftSuggestionsResponse result = service.suggest(NEXT_MONDAY, MANAGER);

        // Assert
        assertEquals(List.of(), result.shifts());
        assertEquals(7, result.gaps().size(), "every day is uncovered");
        assertEquals("No caregiver has set their availability yet, so there's nothing to schedule.", result.message());
        verifyNoInteractions(claudeClient);
    }

    @Test
    void suggest_isForManagersOnly() {
        UserHeaders caregiver = new UserHeaders("kc-2", "CAREGIVER", null);

        ForbiddenException e = assertThrows(ForbiddenException.class, () -> service.suggest(NEXT_MONDAY, caregiver));

        assertEquals("Only managers can get schedule suggestions.", e.getMessage());
        verifyNoInteractions(userClient, scheduleClient, claudeClient);
    }

    @Test
    void suggest_rejectsAMissingOrPastWeek() {
        assertEquals("Pick a week first.",
                assertThrows(InvalidRequestException.class, () -> service.suggest(null, MANAGER)).getMessage());
        assertEquals("That week is already over. Pick this week or a later one.",
                assertThrows(InvalidRequestException.class, () -> service.suggest(LocalDate.parse("2026-12-07"), MANAGER)).getMessage());
        verifyNoInteractions(userClient, scheduleClient, claudeClient);
    }

    @Test
    void coverageGaps_handlesOverlapsAndShiftsOutsideCoverageHours() {
        // 07:00-09:00 starts before coverage, 09:00-12:00 and 11:00-13:00 overlap, 19:00-22:00 runs past the end
        Map<Integer, List<ScheduledShift>> scheduled = Map.of(
                2, List.of(new ScheduledShift(2, "kc-2", NEXT_MONDAY, time("07:00"), time("09:00")),
                        new ScheduledShift(2, "kc-2", NEXT_MONDAY, time("19:00"), time("22:00"))),
                4, List.of(new ScheduledShift(4, "kc-4", NEXT_MONDAY, time("09:00"), time("12:00"))));
        List<ShiftSuggestion> suggested = List.of(
                new ShiftSuggestion(5, "kc-5", "c5@example.com", NEXT_MONDAY, time("11:00"), time("13:00"), "x"));

        List<CoverageGap> gaps = service.coverageGaps(NEXT_MONDAY, NEXT_MONDAY, scheduled, suggested);

        assertEquals(List.of(new CoverageGap(NEXT_MONDAY, time("13:00"), time("19:00"))), gaps);
    }

    @Test
    void coverageGaps_aFullyCoveredDayHasNone() {
        List<ShiftSuggestion> suggested = List.of(
                new ShiftSuggestion(2, "kc-2", "c2@example.com", NEXT_MONDAY, time("08:00"), time("14:00"), "x"),
                new ShiftSuggestion(4, "kc-4", "c4@example.com", NEXT_MONDAY, time("13:30"), time("20:00"), "x"));

        assertEquals(List.of(), service.coverageGaps(NEXT_MONDAY, NEXT_MONDAY, Map.of(), suggested));
    }

    private static LocalTime time(String hhmm) {
        return LocalTime.parse(hhmm);
    }
}

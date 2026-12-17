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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Schedule suggestions for managers: Claude plans a week from everyone's availability and the shifts
 * already scheduled. Every shift Claude proposes is checked here against the same rules schedule-service
 * applies, and the ones that break a rule are left out, so the page only offers shifts that can be created.
 */
@Service
@Slf4j
public class ShiftSuggestionService {

    private final UserClient userClient;
    private final ScheduleClient scheduleClient;
    private final ClaudeScheduleClient claudeClient;
    private final Clock clock;
    private final LocalTime coverageStart;
    private final LocalTime coverageEnd;

    public ShiftSuggestionService(UserClient userClient,
                                  ScheduleClient scheduleClient,
                                  ClaudeScheduleClient claudeClient,
                                  Clock clock,
                                  @Value("${ai.schedule.coverage-start}") String coverageStart,
                                  @Value("${ai.schedule.coverage-end}") String coverageEnd) {
        this.userClient = userClient;
        this.scheduleClient = scheduleClient;
        this.claudeClient = claudeClient;
        this.clock = clock;
        this.coverageStart = LocalTime.parse(coverageStart);
        this.coverageEnd = LocalTime.parse(coverageEnd);
    }

    public ShiftSuggestionsResponse suggest(LocalDate anyDayOfWeek, UserHeaders user) {
        // Checked first, so a bad request costs nothing. schedule-service and user-service check the title too.
        if (!"MANAGER".equalsIgnoreCase(user.title())) {
            throw new ForbiddenException("Only managers can get schedule suggestions.");
        }
        if (anyDayOfWeek == null) {
            throw new InvalidRequestException("Pick a week first.");
        }
        LocalDate weekStart = anyDayOfWeek.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);
        ZonedDateTime now = ZonedDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        if (weekEnd.isBefore(today)) {
            throw new InvalidRequestException("That week is already over. Pick this week or a later one.");
        }

        Map<String, Caregiver> caregiversByKeycloakId = userClient.getCaregivers(user).stream()
                .collect(Collectors.toMap(Caregiver::keycloakId, Function.identity(), (a, b) -> a));
        // Only caregivers who are in user-service (that's where the user id for creating a shift comes from)
        Map<Integer, List<AvailabilitySlot>> availability = scheduleClient.getAllAvailability(user).stream()
                .filter(slot -> caregiversByKeycloakId.containsKey(slot.keycloakId()))
                .collect(Collectors.groupingBy(slot -> caregiversByKeycloakId.get(slot.keycloakId()).id()));
        Map<Integer, List<ScheduledShift>> scheduled = scheduleClient.getAllShifts(user).stream()
                .filter(shift -> !shift.date().isBefore(weekStart) && !shift.date().isAfter(weekEnd))
                .collect(Collectors.groupingBy(ScheduledShift::userId));

        // Days before today can't be planned any more
        LocalDate firstDay = weekStart.isBefore(today) ? today : weekStart;
        if (availability.isEmpty()) {
            // Nothing to plan with: don't pay for a Claude call
            return new ShiftSuggestionsResponse(weekStart, List.of(),
                    coverageGaps(firstDay, weekEnd, scheduled, List.of()), 0,
                    "No caregiver has set their availability yet, so there's nothing to schedule.");
        }

        ShiftPlan plan = claudeClient.planWeek(
                new WeekToPlan(now, firstDay, weekEnd, coverageStart, coverageEnd, availability, scheduled));
        List<PlannedShift> planned = plan.shifts() == null ? List.of() : plan.shifts();

        Map<Integer, Caregiver> caregiversById = caregiversByKeycloakId.values().stream()
                .collect(Collectors.toMap(Caregiver::id, Function.identity()));
        List<ShiftSuggestion> accepted = new ArrayList<>();
        for (PlannedShift shift : planned) {
            Optional<ShiftSuggestion> checked = check(shift, firstDay, weekEnd, caregiversById, availability, scheduled, accepted);
            if (checked.isPresent()) {
                accepted.add(checked.get());
            } else {
                log.warn("Left out a suggested shift that breaks the rules: {}", shift);
            }
        }
        accepted.sort(Comparator.comparing(ShiftSuggestion::date).thenComparing(ShiftSuggestion::start));
        return new ShiftSuggestionsResponse(weekStart, accepted, coverageGaps(firstDay, weekEnd, scheduled, accepted),
                planned.size() - accepted.size(), null);
    }

    /** Coverage hours on each day that are still empty if every suggestion is created. */
    List<CoverageGap> coverageGaps(LocalDate firstDay, LocalDate lastDay,
                                   Map<Integer, List<ScheduledShift>> scheduled, List<ShiftSuggestion> suggested) {
        List<CoverageGap> gaps = new ArrayList<>();
        for (LocalDate date = firstDay; !date.isAfter(lastDay); date = date.plusDays(1)) {
            LocalDate day = date;
            // [start, end] of everything on that day, sorted by start
            List<LocalTime[]> busy = new ArrayList<>();
            scheduled.values().stream().flatMap(List::stream).filter(s -> s.date().equals(day))
                    .forEach(s -> busy.add(new LocalTime[]{s.start(), s.end()}));
            suggested.stream().filter(s -> s.date().equals(day))
                    .forEach(s -> busy.add(new LocalTime[]{s.start(), s.end()}));
            busy.sort(Comparator.comparing(interval -> interval[0]));

            LocalTime coveredUntil = coverageStart;
            for (LocalTime[] interval : busy) {
                if (interval[0].isAfter(coveredUntil) && coveredUntil.isBefore(coverageEnd)) {
                    gaps.add(new CoverageGap(day, coveredUntil, interval[0].isBefore(coverageEnd) ? interval[0] : coverageEnd));
                }
                if (interval[1].isAfter(coveredUntil)) coveredUntil = interval[1];
            }
            if (coveredUntil.isBefore(coverageEnd)) {
                gaps.add(new CoverageGap(day, coveredUntil, coverageEnd));
            }
        }
        return gaps;
    }

    /** The shift as a suggestion if it follows the rules, or empty if it doesn't. */
    private static Optional<ShiftSuggestion> check(PlannedShift shift, LocalDate firstDay, LocalDate lastDay,
                                                   Map<Integer, Caregiver> caregivers,
                                                   Map<Integer, List<AvailabilitySlot>> availability,
                                                   Map<Integer, List<ScheduledShift>> scheduled,
                                                   List<ShiftSuggestion> alreadyAccepted) {
        Caregiver caregiver = caregivers.get(shift.caregiverId());
        if (caregiver == null) return Optional.empty();
        LocalDate date;
        LocalTime start;
        LocalTime end;
        try {
            date = LocalDate.parse(shift.date());
            start = LocalTime.parse(shift.start());
            end = LocalTime.parse(shift.end());
        } catch (DateTimeParseException | NullPointerException e) {
            return Optional.empty();
        }
        boolean inWeek = !date.isBefore(firstDay) && !date.isAfter(lastDay);
        boolean inAvailability = availability.getOrDefault(caregiver.id(), List.of()).stream()
                .anyMatch(slot -> slot.day() == date.getDayOfWeek() && slot.contains(start, end));
        boolean overlapsScheduled = scheduled.getOrDefault(caregiver.id(), List.of()).stream()
                .anyMatch(s -> s.date().equals(date) && s.overlaps(start, end));
        boolean overlapsSuggested = alreadyAccepted.stream()
                .anyMatch(s -> s.userId().equals(caregiver.id()) && s.date().equals(date)
                        && start.isBefore(s.end()) && s.start().isBefore(end));
        if (!start.isBefore(end) || !inWeek || !inAvailability || overlapsScheduled || overlapsSuggested) {
            return Optional.empty();
        }
        return Optional.of(new ShiftSuggestion(caregiver.id(), caregiver.keycloakId(), caregiver.email(),
                date, start, end, shift.reason()));
    }
}

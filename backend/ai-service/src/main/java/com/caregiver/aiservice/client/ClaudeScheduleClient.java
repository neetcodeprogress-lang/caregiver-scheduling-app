package com.caregiver.aiservice.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessage;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import com.caregiver.aiservice.dto.AvailabilitySlot;
import com.caregiver.aiservice.dto.ScheduledShift;
import com.caregiver.aiservice.dto.ShiftPlan;
import com.caregiver.aiservice.exceptions.UnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Asks Claude to plan a week of shifts. Caregivers are named only by their user id. */
@Component
public class ClaudeScheduleClient {

    static final String SYSTEM_PROMPT = """
            You help the manager of a small home-care team plan shifts. The team looks after one person, who \
            needs a caregiver on duty during the coverage hours every day.

            Propose new shifts so the coverage hours are covered on each day you're given:
            - A shift must fall inside that caregiver's availability on that day. Check the start and the end.
            - Shifts already scheduled stay as they are and count toward coverage. Don't overlap them, and \
            don't give one caregiver two shifts that overlap.
            - One caregiver at a time is enough. Avoid two caregivers on at once, apart from a handover of \
            at most 30 minutes.
            - Spread the hours fairly: keep each caregiver's total for the week (already scheduled plus \
            proposed) as even as their availability allows.
            - Prefer shifts of 4 to 8 hours. Make one longer only when nobody else is available that day.
            - If nobody is available for some coverage hours, leave them uncovered; the manager is told separately.
            - Use dates as yyyy-MM-dd and 24-hour HH:mm times on the hour or half hour.

            Give each shift a one-sentence reason without naming the caregiver; the page shows who it is.""";

    private static final DateTimeFormatter NOW = DateTimeFormatter.ofPattern("EEE yyyy-MM-dd HH:mm z", Locale.US);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE yyyy-MM-dd", Locale.US);

    private final AnthropicClient anthropicClient;
    private final String apiKey;
    private final String model;

    public ClaudeScheduleClient(AnthropicClient anthropicClient,
                                @Value("${ai.anthropic.api-key:}") String apiKey,
                                @Value("${ai.model}") String model) {
        this.anthropicClient = anthropicClient;
        this.apiKey = apiKey;
        this.model = model;
    }

    /** What Claude gets to plan with. Availability and shifts are keyed by caregiver user id. */
    public record WeekToPlan(ZonedDateTime now, LocalDate firstDay, LocalDate lastDay,
                             LocalTime coverageStart, LocalTime coverageEnd,
                             Map<Integer, List<AvailabilitySlot>> availability,
                             Map<Integer, List<ScheduledShift>> scheduled) {
    }

    public ShiftPlan planWeek(WeekToPlan week) {
        ClaudeSupport.requireApiKey(apiKey);

        StructuredMessageCreateParams<ShiftPlan> params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(16000L)
                .system(SYSTEM_PROMPT)
                .addUserMessage(buildWeekText(week))
                .outputConfig(ShiftPlan.class, BetaOutputConfig.Effort.MEDIUM)
                .fallbacksDefault()
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .build();

        StructuredMessage<ShiftPlan> response;
        try {
            response = anthropicClient.beta().messages().create(params);
        } catch (AnthropicException e) {
            throw ClaudeSupport.unavailable(e);
        }
        ClaudeSupport.logUsage("schedule", response.model().asString(), response.stopReason(), response.usage());
        if (ClaudeSupport.isRefusal(response.stopReason())) {
            throw new UnavailableException("Claude declined to plan this week.");
        }
        try {
            return response.content().stream()
                    .flatMap(block -> block.text().stream())
                    .map(text -> text.text())
                    .filter(plan -> plan != null && plan.shifts() != null)
                    .findFirst()
                    .orElseThrow(() -> new UnavailableException("Claude's answer had no schedule in it."));
        } catch (AnthropicException e) {
            // The JSON didn't match the schema, e.g. cut off at max_tokens
            throw new UnavailableException("Claude's answer couldn't be read. Try again.", e);
        }
    }

    /** One line per day: who is available and what's already scheduled, so Claude doesn't have to work it out. */
    static String buildWeekText(WeekToPlan week) {
        StringBuilder text = new StringBuilder()
                .append("It is now ").append(NOW.format(week.now())).append(".\n")
                .append("Coverage hours: a caregiver on duty every day from ").append(week.coverageStart())
                .append(" to ").append(week.coverageEnd()).append(".\n\n")
                .append("Days to plan, with each caregiver's availability that day and the shifts already scheduled:\n<days>\n");
        for (LocalDate date = week.firstDay(); !date.isAfter(week.lastDay()); date = date.plusDays(1)) {
            LocalDate day = date;
            List<String> available = new TreeMap<>(week.availability()).entrySet().stream()
                    .flatMap(e -> e.getValue().stream()
                            .filter(slot -> slot.day() == day.getDayOfWeek())
                            .map(slot -> "caregiver " + e.getKey() + " " + slot.start() + "-" + slot.end()))
                    .toList();
            List<String> scheduled = new TreeMap<>(week.scheduled()).entrySet().stream()
                    .flatMap(e -> e.getValue().stream()
                            .filter(shift -> shift.date().equals(day))
                            .sorted(Comparator.comparing(ScheduledShift::start))
                            .map(shift -> "caregiver " + e.getKey() + " " + shift.start() + "-" + shift.end()))
                    .toList();
            text.append(DAY.format(day)).append(": available ")
                    .append(available.isEmpty() ? "nobody" : String.join(", ", available));
            if (!scheduled.isEmpty()) {
                text.append("; already scheduled ").append(String.join(", ", scheduled));
            }
            text.append('\n');
        }
        return text.append("</days>").toString();
    }
}

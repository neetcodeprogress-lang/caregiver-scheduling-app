package com.caregiver.aiservice.client;

import com.caregiver.aiservice.dto.AvailabilitySlot;
import com.caregiver.aiservice.dto.ScheduledShift;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.UnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

/**
 * Reads availability and shifts from schedule-service, as the user who made the request.
 * Both endpoints are manager-only there too, and the forwarded headers keep that check working.
 */
@Component
@RequiredArgsConstructor
public class ScheduleClient {

    static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final String UNAVAILABLE = "Couldn't load the schedule right now. Try again in a minute.";

    private final WebClient.Builder webClientBuilder;

    public List<AvailabilitySlot> getAllAvailability(UserHeaders user) {
        return getList("http://schedule-service/api/schedule/availability", AvailabilitySlot.class, user);
    }

    public List<ScheduledShift> getAllShifts(UserHeaders user) {
        return getList("http://schedule-service/api/schedule/shift", ScheduledShift.class, user);
    }

    private <T> List<T> getList(String url, Class<T> type, UserHeaders user) {
        List<T> items = webClientBuilder.build()
                .get()
                .uri(url)
                .headers(user::copyTo)
                .retrieve()
                .bodyToFlux(type)
                .collectList()
                .timeout(TIMEOUT)
                .onErrorMap(e -> new UnavailableException(UNAVAILABLE, e))
                .block();
        return items == null ? List.of() : items;
    }
}

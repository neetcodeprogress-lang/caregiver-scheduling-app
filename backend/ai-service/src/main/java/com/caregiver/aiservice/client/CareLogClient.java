package com.caregiver.aiservice.client;

import com.caregiver.aiservice.dto.CareLogEntry;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.UnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

/** Reads care logs from carelog-service (GET /api/carelog?days=N), as the user who made the request. */
@Component
@RequiredArgsConstructor
public class CareLogClient {

    static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final WebClient.Builder webClientBuilder;

    /** Logs from the last {@code days} days, newest first. Throws UnavailableException if carelog-service fails. */
    public List<CareLogEntry> getRecentLogs(int days, UserHeaders user) {
        List<CareLogEntry> logs = webClientBuilder.build()
                .get()
                .uri("http://carelog-service/api/carelog?days={days}", days)
                .headers(user::copyTo)
                .retrieve()
                .bodyToFlux(CareLogEntry.class)
                .collectList()
                .timeout(TIMEOUT)
                // Can't connect, an error status, a timeout: all mean "no logs to work with right now"
                .onErrorMap(e -> new UnavailableException("Couldn't load the care logs right now. Try again in a minute.", e))
                .block();
        return logs == null ? List.of() : logs;
    }
}

package com.caregiver.aiservice.client;

import com.caregiver.aiservice.dto.Caregiver;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.UnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

/** Reads the caregivers from user-service (GET /api/user, manager-only), as the user who made the request. */
@Component
@RequiredArgsConstructor
public class UserClient {

    static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final WebClient.Builder webClientBuilder;

    public List<Caregiver> getCaregivers(UserHeaders user) {
        List<Caregiver> users = webClientBuilder.build()
                .get()
                .uri("http://user-service/api/user")
                .headers(user::copyTo)
                .retrieve()
                .bodyToFlux(Caregiver.class)
                .collectList()
                .timeout(TIMEOUT)
                .onErrorMap(e -> new UnavailableException("Couldn't load the caregivers right now. Try again in a minute.", e))
                .block();
        return users == null ? List.of() : users.stream().filter(u -> "CAREGIVER".equalsIgnoreCase(u.title())).toList();
    }
}

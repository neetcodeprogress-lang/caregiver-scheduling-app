package com.caregiver.aiservice.client;

import com.caregiver.aiservice.dto.CareLogEntry;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.UnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for CareLogClient. Instead of a real carelog-service, the WebClient gets a fake "exchange function"
 * that records the request it was given and answers with a canned response.
 */
class CareLogClientTest {

    private final AtomicReference<ClientRequest> sentRequest = new AtomicReference<>();

    private CareLogClient clientAnswering(ClientResponse response) {
        WebClient.Builder builder = WebClient.builder().exchangeFunction(request -> {
            sentRequest.set(request);
            return Mono.just(response);
        });
        return new CareLogClient(builder);
    }

    @Test
    void getRecentLogs_asksForTheLastNDays_asTheCallingUser() {
        // Arrange
        CareLogClient client = clientAnswering(ClientResponse.create(HttpStatus.OK)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body("""
                        [{"id":"log-1","category":"FOOD","description":"Toast","authorKeycloakId":"kc-1",
                          "authorEmail":"caregiver@example.com","createdAt":"2026-12-15T08:30:00Z"}]""")
                .build());

        // Act
        List<CareLogEntry> logs = client.getRecentLogs(30, new UserHeaders("kc-1", "CAREGIVER", null));

        // Assert: the request
        ClientRequest request = sentRequest.get();
        assertEquals("http://carelog-service/api/carelog?days=30", request.url().toString());
        assertEquals("kc-1", request.headers().getFirst("X-User-Id"));
        assertEquals("CAREGIVER", request.headers().getFirst("X-User-Title"));
        assertNull(request.headers().getFirst("X-User-Email"), "headers that weren't set aren't sent");

        // Assert: the answer, without the author fields
        assertEquals(List.of(new CareLogEntry("FOOD", "Toast", Instant.parse("2026-12-15T08:30:00Z"))), logs);
    }

    @Test
    void getRecentLogs_whenCarelogServiceFails_throwsUnavailable() {
        // Arrange
        CareLogClient client = clientAnswering(ClientResponse.create(HttpStatus.INTERNAL_SERVER_ERROR).build());

        // Act + Assert
        assertThrows(UnavailableException.class,
                () -> client.getRecentLogs(30, new UserHeaders("kc-1", null, null)));
    }
}

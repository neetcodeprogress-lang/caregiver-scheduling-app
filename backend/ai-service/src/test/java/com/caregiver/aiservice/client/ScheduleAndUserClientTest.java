package com.caregiver.aiservice.client;

import com.caregiver.aiservice.dto.AvailabilitySlot;
import com.caregiver.aiservice.dto.Caregiver;
import com.caregiver.aiservice.dto.ScheduledShift;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for ScheduleClient and UserClient. The WebClient gets a fake "exchange function" that records
 * the request and answers with a canned response, instead of a real service.
 */
class ScheduleAndUserClientTest {

    private static final UserHeaders MANAGER = new UserHeaders("kc-manager", "MANAGER", "manager@example.com");

    private final AtomicReference<ClientRequest> sentRequest = new AtomicReference<>();

    private WebClient.Builder answering(ClientResponse response) {
        return WebClient.builder().exchangeFunction(request -> {
            sentRequest.set(request);
            return Mono.just(response);
        });
    }

    private static ClientResponse json(String body) {
        return ClientResponse.create(HttpStatus.OK)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(body)
                .build();
    }

    @Test
    void getAllAvailability_asksScheduleService_asTheManager() {
        ScheduleClient client = new ScheduleClient(answering(json("""
                [{"id":7,"keycloakId":"kc-2","day":"MONDAY","start":"09:00","end":"17:00"}]""")));

        List<AvailabilitySlot> slots = client.getAllAvailability(MANAGER);

        assertEquals("http://schedule-service/api/schedule/availability", sentRequest.get().url().toString());
        assertEquals("MANAGER", sentRequest.get().headers().getFirst("X-User-Title"));
        assertEquals(List.of(new AvailabilitySlot("kc-2", DayOfWeek.MONDAY, LocalTime.parse("09:00"), LocalTime.parse("17:00"))), slots);
    }

    @Test
    void getAllShifts_asksScheduleService_asTheManager() {
        ScheduleClient client = new ScheduleClient(answering(json("""
                [{"id":3,"userId":2,"keycloakId":"kc-2","date":"2026-12-21","start":"10:00","end":"12:00"}]""")));

        List<ScheduledShift> shifts = client.getAllShifts(MANAGER);

        assertEquals("http://schedule-service/api/schedule/shift", sentRequest.get().url().toString());
        assertEquals("kc-manager", sentRequest.get().headers().getFirst("X-User-Id"));
        assertEquals(List.of(new ScheduledShift(2, "kc-2", LocalDate.parse("2026-12-21"), LocalTime.parse("10:00"), LocalTime.parse("12:00"))), shifts);
    }

    @Test
    void scheduleClient_whenScheduleServiceFails_throwsUnavailable() {
        ScheduleClient client = new ScheduleClient(answering(ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build()));

        UnavailableException e = assertThrows(UnavailableException.class, () -> client.getAllAvailability(MANAGER));

        assertEquals("Couldn't load the schedule right now. Try again in a minute.", e.getMessage());
    }

    @Test
    void getCaregivers_asksUserService_andKeepsOnlyCaregivers() {
        UserClient client = new UserClient(answering(json("""
                [{"id":1,"keycloakId":"kc-manager","email":"manager@example.com","title":"MANAGER","phoneNumber":null},
                 {"id":2,"keycloakId":"kc-2","email":"c2@example.com","title":"CAREGIVER","phoneNumber":"555-0100"}]""")));

        List<Caregiver> caregivers = client.getCaregivers(MANAGER);

        assertEquals("http://user-service/api/user", sentRequest.get().url().toString());
        assertEquals("MANAGER", sentRequest.get().headers().getFirst("X-User-Title"));
        assertEquals(List.of(new Caregiver(2, "kc-2", "c2@example.com", "CAREGIVER")), caregivers);
    }

    @Test
    void userClient_whenUserServiceFails_throwsUnavailable() {
        UserClient client = new UserClient(answering(ClientResponse.create(HttpStatus.INTERNAL_SERVER_ERROR).build()));

        UnavailableException e = assertThrows(UnavailableException.class, () -> client.getCaregivers(MANAGER));

        assertEquals("Couldn't load the caregivers right now. Try again in a minute.", e.getMessage());
    }
}

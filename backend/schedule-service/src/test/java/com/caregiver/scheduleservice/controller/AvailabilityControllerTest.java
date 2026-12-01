package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.exceptions.AvailabilityNotFoundException;
import com.caregiver.scheduleservice.service.AvailabilityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web slice test: starts only the web layer (this controller, GlobalControllerAdvice, JSON conversion)
 * and sends fake HTTP requests with MockMvc. No server, database, Kafka or Eureka.
 * The service is a Mockito mock registered as a Spring bean with {@code @MockitoBean}.
 *
 * The X-User-* headers are set by hand here; in the running app the gateway adds them.
 */
@WebMvcTest(AvailabilityController.class)
class AvailabilityControllerTest {

    private static final String KEYCLOAK_ID = "kc-caregiver-1";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AvailabilityService availabilityService;

    // ---------- GET /api/schedule/availability ----------

    @Test
    void getAllAvailability_returnsEveryAvailabilityAsJson() throws Exception {
        // Arrange
        when(availabilityService.getAllAvailability()).thenReturn(List.of(
                AvailabilityResponse.builder().id(1).userId(7).keycloakId(KEYCLOAK_ID)
                        .day(DayOfWeek.MONDAY).start(LocalTime.of(8, 0)).end(LocalTime.of(17, 0)).build(),
                AvailabilityResponse.builder().id(2).userId(8).keycloakId("kc-caregiver-2")
                        .day(DayOfWeek.TUESDAY).start(LocalTime.of(9, 0)).end(LocalTime.of(13, 0)).build()));

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/availability"));

        // Assert
        response
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].keycloakId").value(KEYCLOAK_ID))
                .andExpect(jsonPath("$[0].day").value("MONDAY"))
                .andExpect(jsonPath("$[0].start").value("08:00"))
                .andExpect(jsonPath("$[1].userId").value(8));
    }

    // ---------- GET /api/schedule/availability/{userId} (manager only) ----------

    @Test
    void getUserAvailability_asManager_returnsThatUsersAvailability() throws Exception {
        // Arrange
        when(availabilityService.getAvailability(7)).thenReturn(List.of(AvailabilityResponse.builder()
                .id(1).userId(7).keycloakId(KEYCLOAK_ID)
                .day(DayOfWeek.MONDAY).start(LocalTime.of(8, 0)).end(LocalTime.of(17, 0)).build()));

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/availability/7").header("X-User-Title", "MANAGER"));

        // Assert
        response
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value(7))
                .andExpect(jsonPath("$[0].start").value("08:00")) // @JsonFormat("HH:mm"), not 08:00:00
                .andExpect(jsonPath("$[0].end").value("17:00"));
    }

    @Test
    void getUserAvailability_asCaregiver_isRejectedAndNeverCallsTheService() throws Exception {
        // Arrange: nothing to set up; the title check happens before the service is called

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/availability/7").header("X-User-Title", "CAREGIVER"));

        // Assert
        // Current behaviour: GlobalControllerAdvice maps UserForbiddenException to 422.
        // 403 Forbidden would be the usual status; if you change the advice, change this line.
        response
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string("Only Managers can view other users"));
        verifyNoInteractions(availabilityService);
    }

    @Test
    void getUserAvailability_titleIsCaseInsensitive() throws Exception {
        // Arrange
        when(availabilityService.getAvailability(7)).thenReturn(List.of());

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/availability/7").header("X-User-Title", "manager"));

        // Assert
        response
                .andExpect(status().isOk());
    }

    @Test
    void getUserAvailability_withoutTitleHeader_isBadRequest() throws Exception {
        // Arrange: no X-User-Title header (a request that didn't come through the gateway)

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/availability/7"));

        // Assert
        response
                .andExpect(status().isBadRequest());
        verifyNoInteractions(availabilityService);
    }

    @Test
    void getUserAvailability_userHasNoAvailability_isMappedByTheAdvice() throws Exception {
        // Arrange
        when(availabilityService.getAvailability(7))
                .thenThrow(new AvailabilityNotFoundException("No availability found for user 7"));

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/availability/7").header("X-User-Title", "MANAGER"));

        // Assert (current behaviour: 422 with the exception message as the body)
        response
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string("No availability found for user 7"));
    }

    // ---------- GET /api/schedule/availability/me ----------

    @Test
    void getMyAvailability_usesTheKeycloakIdFromTheHeader() throws Exception {
        // Arrange
        when(availabilityService.getAvailabilityByKeycloakId(KEYCLOAK_ID)).thenReturn(List.of(AvailabilityResponse.builder()
                .id(1).userId(7).keycloakId(KEYCLOAK_ID)
                .day(DayOfWeek.FRIDAY).start(LocalTime.of(9, 0)).end(LocalTime.of(12, 0)).build()));

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/availability/me").header("X-User-Id", KEYCLOAK_ID));

        // Assert
        response
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].day").value("FRIDAY"));
    }
}

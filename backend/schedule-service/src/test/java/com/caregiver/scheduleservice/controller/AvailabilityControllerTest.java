package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.exceptions.AvailabilityNotFoundException;
import com.caregiver.scheduleservice.service.AvailabilityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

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
 * Tests for AvailabilityController: sends fake HTTP requests with MockMvc and checks the responses.
 * Only the web layer starts (no server, database or Kafka), and AvailabilityService is a fake.
 * The X-User-* headers are set by hand here; in the running app the gateway adds them.
 */
@WebMvcTest(AvailabilityController.class)
class AvailabilityControllerTest {

    private static final String KEYCLOAK_ID = "kc-caregiver-1";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private AvailabilityService availabilityService;

    @Test
    void getAllAvailability_asManager_returnsListAsJson() throws Exception {
        // Arrange
        when(availabilityService.getAllAvailability()).thenReturn(List.of(mondayAvailability()));

        // Act + Assert
        mockMvc.perform(get("/api/schedule/availability").header("X-User-Title", "MANAGER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].keycloakId").value(KEYCLOAK_ID))
                .andExpect(jsonPath("$[0].day").value("MONDAY"))
                .andExpect(jsonPath("$[0].start").value("08:00"))
                .andExpect(jsonPath("$[0].end").value("17:00"));
    }

    @Test
    void getAllAvailability_asCaregiver_isRejected() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/schedule/availability").header("X-User-Title", "CAREGIVER"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Only Managers can view everyone's availability"));

        verifyNoInteractions(availabilityService);
    }

    @Test
    void getUserAvailability_asManager_looksUpByKeycloakId() throws Exception {
        // Arrange
        when(availabilityService.getAvailability(KEYCLOAK_ID)).thenReturn(List.of(mondayAvailability()));

        // Act + Assert
        mockMvc.perform(get("/api/schedule/availability/" + KEYCLOAK_ID).header("X-User-Title", "MANAGER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].keycloakId").value(KEYCLOAK_ID))
                .andExpect(jsonPath("$[0].userId").doesNotExist());
    }

    @Test
    void getUserAvailability_noneSaved_returns404() throws Exception {
        // Arrange
        when(availabilityService.getAvailability(KEYCLOAK_ID))
                .thenThrow(new AvailabilityNotFoundException("No availability found for user " + KEYCLOAK_ID));

        // Act + Assert
        mockMvc.perform(get("/api/schedule/availability/" + KEYCLOAK_ID).header("X-User-Title", "MANAGER"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("No availability found for user " + KEYCLOAK_ID));
    }

    @Test
    void getUserAvailability_asCaregiver_isRejected() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/schedule/availability/" + KEYCLOAK_ID).header("X-User-Title", "CAREGIVER"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Only Managers can view other users"));
    }

    @Test
    void getMyAvailability_usesTheKeycloakIdFromTheHeader() throws Exception {
        // Arrange
        when(availabilityService.getAvailabilityByKeycloakId(KEYCLOAK_ID)).thenReturn(List.of(mondayAvailability()));

        // Act + Assert
        mockMvc.perform(get("/api/schedule/availability/me").header("X-User-Id", KEYCLOAK_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].day").value("MONDAY"));
    }

    private static AvailabilityResponse mondayAvailability() {
        return AvailabilityResponse.builder()
                .id(1).keycloakId(KEYCLOAK_ID)
                .day(DayOfWeek.MONDAY).start(LocalTime.of(8, 0)).end(LocalTime.of(17, 0))
                .build();
    }
}

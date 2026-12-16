package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.exceptions.ShiftNotFoundException;
import com.caregiver.scheduleservice.service.ShiftService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for ShiftController: sends fake HTTP requests with MockMvc and checks the responses.
 * Only the web layer starts (no server, database or Kafka), and ShiftService is a fake.
 * The X-User-* headers are set by hand here; in the running app the gateway adds them.
 */
@WebMvcTest(ShiftController.class)
class ShiftControllerTest {

    private static final String SHIFT_JSON = """
            {"userId": 7, "date": "2026-12-07", "start": "09:00", "end": "12:00"}
            """;

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ShiftService shiftService;

    @Test
    void createShift_asManager_returns201() throws Exception {
        // Arrange: the JSON above should reach the service as this ShiftRequest
        ShiftRequest expected = ShiftRequest.builder()
                .userId(7).date(LocalDate.of(2026, 12, 7))
                .start(LocalTime.of(9, 0)).end(LocalTime.of(12, 0))
                .build();
        when(shiftService.createShift(expected)).thenReturn("Shift created successfully");

        // Act: this endpoint runs in the background (it returns a CompletableFuture),
        // so MockMvc needs two steps: start the request, then collect the finished response
        MvcResult started = mockMvc.perform(post("/api/schedule/shift")
                        .header("X-User-Title", "MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SHIFT_JSON))
                .andReturn();

        // Assert
        mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isCreated())
                .andExpect(content().string("Shift created successfully"));
    }

    @Test
    void createShift_overlapping_returns409WithTheReason() throws Exception {
        // Arrange
        when(shiftService.createShift(any())).thenThrow(
                new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift"));

        // Act
        MvcResult started = mockMvc.perform(post("/api/schedule/shift")
                        .header("X-User-Title", "MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SHIFT_JSON))
                .andReturn();

        // Assert: plain text like the other errors, so the Shift page can show it
        mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isConflict())
                .andExpect(content().string("Shift overlaps with an existing scheduled shift"));
    }

    @Test
    void createShift_outsideAvailability_returns400WithTheReason() throws Exception {
        // Arrange
        when(shiftService.createShift(any())).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Shift time is outside caregiver availability"));

        // Act
        MvcResult started = mockMvc.perform(post("/api/schedule/shift")
                        .header("X-User-Title", "MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SHIFT_JSON))
                .andReturn();

        // Assert
        mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Shift time is outside caregiver availability"));
    }

    @Test
    void createShift_asCaregiver_isRejected() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/api/schedule/shift")
                        .header("X-User-Title", "CAREGIVER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SHIFT_JSON))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Only Managers can schedule shifts"));
    }

    @Test
    void getAllShifts_returnsShiftsAsJson() throws Exception {
        // Arrange
        when(shiftService.getAllShifts()).thenReturn(List.of(ShiftResponse.builder()
                .id(1).userId(7).keycloakId("kc-caregiver-1")
                .date(LocalDate.of(2026, 12, 7)).start(LocalTime.of(9, 0)).end(LocalTime.of(12, 0))
                .build()));

        // Act + Assert
        mockMvc.perform(get("/api/schedule/shift").header("X-User-Title", "MANAGER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].date").value("2026-12-07"))
                .andExpect(jsonPath("$[0].start").value("09:00"))
                .andExpect(jsonPath("$[0].end").value("12:00"));
    }

    @Test
    void deleteShift_returns204() throws Exception {
        // Act + Assert
        mockMvc.perform(delete("/api/schedule/shift/1").header("X-User-Title", "MANAGER"))
                .andExpect(status().isNoContent());

        verify(shiftService).deleteShift(1);
    }

    @Test
    void deleteShift_unknownId_returns404() throws Exception {
        // Arrange
        doThrow(new ShiftNotFoundException("Shift not found")).when(shiftService).deleteShift(99);

        // Act + Assert
        mockMvc.perform(delete("/api/schedule/shift/99").header("X-User-Title", "MANAGER"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Shift not found"));
    }

    @Test
    void getAllShifts_asCaregiver_isRejected() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/schedule/shift").header("X-User-Title", "CAREGIVER"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Only Managers can view all shifts"));

        verifyNoInteractions(shiftService);
    }

    @Test
    void deleteShift_asCaregiver_isRejected() throws Exception {
        // Act + Assert
        mockMvc.perform(delete("/api/schedule/shift/1").header("X-User-Title", "CAREGIVER"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Only Managers can delete shifts"));

        verifyNoInteractions(shiftService);
    }
}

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
import org.springframework.test.web.servlet.ResultActions;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web slice test for ShiftController (see AvailabilityControllerTest for how the slice works).
 *
 * The circuit breaker and time limiter annotations are NOT active in a web slice, so these tests
 * check the controller on its own. The circuit-breaker fallback bug is covered by the integration tests.
 *
 * POST returns a CompletableFuture, which Spring MVC handles asynchronously: the first perform()
 * only starts the request, and asyncDispatch() collects the finished response.
 */
@WebMvcTest(ShiftController.class)
class ShiftControllerTest {

    private static final String KEYCLOAK_ID = "kc-caregiver-1";

    private static final String SHIFT_JSON = """
            {"userId": 7, "date": "2026-12-07", "start": "09:00", "end": "12:00"}
            """;

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ShiftService shiftService;

    // ---------- POST /api/schedule/shift (manager only) ----------

    @Test
    void createShift_asManager_returns201AndPassesTheParsedRequestToTheService() throws Exception {
        // Arrange
        when(shiftService.createShift(any(ShiftRequest.class))).thenReturn("Shift created successfully");

        // Act
        MvcResult started = mockMvc.perform(post("/api/schedule/shift")
                        .header("X-User-Title", "MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SHIFT_JSON))
                .andExpect(request().asyncStarted())
                .andReturn();
        ResultActions response = mockMvc.perform(asyncDispatch(started));

        // Assert
        response
                .andExpect(status().isCreated())
                .andExpect(content().string("Shift created successfully"));
        verify(shiftService).createShift(ShiftRequest.builder()
                .userId(7).date(LocalDate.of(2026, 12, 7))
                .start(LocalTime.of(9, 0)).end(LocalTime.of(12, 0))
                .build());
    }

    @Test
    void createShift_asCaregiver_isRejectedAndNeverCallsTheService() throws Exception {
        // Arrange: nothing to set up; the title check runs before any async work starts

        // Act
        ResultActions response = mockMvc.perform(post("/api/schedule/shift")
                .header("X-User-Title", "CAREGIVER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SHIFT_JSON));

        // Assert (current behaviour: UserForbiddenException is mapped to 422, see GlobalControllerAdvice)
        response
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string("Only Managers can schedule shifts"));
        verifyNoInteractions(shiftService);
    }

    @Test
    void createShift_serviceRejectsOverlap_returns409() throws Exception {
        // Arrange
        when(shiftService.createShift(any(ShiftRequest.class))).thenThrow(
                new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift"));

        // Act
        MvcResult started = mockMvc.perform(post("/api/schedule/shift")
                        .header("X-User-Title", "MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SHIFT_JSON))
                .andExpect(request().asyncStarted())
                .andReturn();
        ResultActions response = mockMvc.perform(asyncDispatch(started));

        // Assert: the exception from inside the CompletableFuture still becomes its HTTP status
        response
                .andExpect(status().isConflict());
    }

    // ---------- GET ----------

    @Test
    void getAllShifts_returnsShiftsAsJson() throws Exception {
        // Arrange
        when(shiftService.getAllShifts()).thenReturn(List.of(shiftResponse(1), shiftResponse(2)));

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/shift"));

        // Assert
        response
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].date").value("2026-12-07"))
                .andExpect(jsonPath("$[0].start").value("09:00"))
                .andExpect(jsonPath("$[0].end").value("12:00"));
    }

    @Test
    void getMyShifts_usesTheKeycloakIdFromTheHeader() throws Exception {
        // Arrange
        when(shiftService.getShiftsByKeycloakId(KEYCLOAK_ID)).thenReturn(List.of(shiftResponse(1)));

        // Act
        ResultActions response = mockMvc.perform(get("/api/schedule/shift/me").header("X-User-Id", KEYCLOAK_ID));

        // Assert
        response
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].keycloakId").value(KEYCLOAK_ID));
    }

    // ---------- DELETE /api/schedule/shift/{id} ----------

    @Test
    void deleteShift_existingShift_returns204() throws Exception {
        // Arrange: the mocked service does nothing, which means "deleted"

        // Act
        ResultActions response = mockMvc.perform(delete("/api/schedule/shift/1"));

        // Assert
        response
                .andExpect(status().isNoContent());
        verify(shiftService).deleteShift(1);
    }

    @Test
    void deleteShift_unknownShift_isMappedByTheAdvice() throws Exception {
        // Arrange
        doThrow(new ShiftNotFoundException("Shift not found")).when(shiftService).deleteShift(99);

        // Act
        ResultActions response = mockMvc.perform(delete("/api/schedule/shift/99"));

        // Assert (current behaviour: 422; 404 Not Found would be the usual status)
        response
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string("Shift not found"));
    }

    // ---------- helpers ----------

    private static ShiftResponse shiftResponse(int id) {
        return ShiftResponse.builder()
                .id(id).userId(7).keycloakId(KEYCLOAK_ID)
                .date(LocalDate.of(2026, 12, 7)).start(LocalTime.of(9, 0)).end(LocalTime.of(12, 0))
                .build();
    }
}

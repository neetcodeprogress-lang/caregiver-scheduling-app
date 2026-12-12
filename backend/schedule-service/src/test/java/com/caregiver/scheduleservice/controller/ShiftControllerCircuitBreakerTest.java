package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.service.ShiftService;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.timelimiter.autoconfigure.TimeLimiterAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.server.ResponseStatusException;

import java.net.ConnectException;
import java.net.URI;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for the circuit breaker around POST /api/schedule/shift.
 * ShiftControllerTest doesn't load Resilience4j, so its annotations do nothing there. This class
 * loads it (the @ImportAutoConfiguration line), so the circuit breaker and its fallback really run,
 * using the "user" settings from application.properties.
 */
@WebMvcTest(ShiftController.class)
@ImportAutoConfiguration({AopAutoConfiguration.class, CircuitBreakerAutoConfiguration.class, TimeLimiterAutoConfiguration.class})
class ShiftControllerCircuitBreakerTest {

    private static final String SHIFT_JSON = """
            {"userId": 7, "date": "2026-12-07", "start": "09:00", "end": "12:00"}
            """;

    @Autowired private MockMvc mockMvc;
    @Autowired private CircuitBreakerRegistry circuitBreakers;
    @MockitoBean private ShiftService shiftService;

    @BeforeEach
    void closeTheCircuit() {
        // The circuit breaker is shared by all tests in this class, so start each one from a clean state
        circuitBreakers.circuitBreaker("user").reset();
    }

    @Test
    void createShift_asCaregiver_isStillRejectedWith403() throws Exception {
        // The fallback must not hide the permission check
        postShift("CAREGIVER")
                .andExpect(status().isForbidden())
                .andExpect(content().string("Only Managers can schedule shifts"));

        verifyNoInteractions(shiftService);
    }

    @Test
    void createShift_whenUserServiceIsDown_returns503() throws Exception {
        // Arrange: calling user-service fails to connect
        when(shiftService.createShift(any())).thenThrow(new WebClientRequestException(
                new ConnectException("Connection refused"), HttpMethod.GET,
                URI.create("http://user-service/api/user/7"), HttpHeaders.EMPTY));

        // Act + Assert
        postShift("MANAGER").andExpect(status().isServiceUnavailable());
    }

    @Test
    void createShift_whenCircuitIsOpen_returns503() throws Exception {
        // Arrange
        circuitBreakers.circuitBreaker("user").transitionToOpenState();

        // Act + Assert
        postShift("MANAGER").andExpect(status().isServiceUnavailable());
        verifyNoInteractions(shiftService);
    }

    @Test
    void createShift_rejectedShifts_doNotOpenTheCircuit() throws Exception {
        // Arrange: the first 6 requests overlap an existing shift, the 7th is fine
        when(shiftService.createShift(any()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift"))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift"))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift"))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift"))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift"))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift"))
                .thenReturn("Shift created successfully");

        // Act + Assert: each rejected shift keeps its 409 (the fallback doesn't replace it)...
        for (int i = 0; i < 6; i++) {
            postShift("MANAGER").andExpect(status().isConflict());
        }
        // ...and they don't count as user-service failures, so the next good shift still goes through
        postShift("MANAGER").andExpect(status().isCreated());
    }

    /** POSTs a shift and returns the final response (the endpoint answers asynchronously). */
    private ResultActions postShift(String title) throws Exception {
        MvcResult started = mockMvc.perform(post("/api/schedule/shift")
                        .header("X-User-Title", title)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SHIFT_JSON))
                .andReturn();
        return mockMvc.perform(asyncDispatch(started));
    }
}

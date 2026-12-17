package com.caregiver.carelogservice.controller;

import com.caregiver.carelogservice.repository.CareLogRepository;
import com.caregiver.carelogservice.service.CareLogService;
import com.caregiver.carelogservice.dto.CareLogRequest;
import com.caregiver.carelogservice.dto.CareLogResponse;
import com.caregiver.carelogservice.model.Category;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for CareLogController: sends fake HTTP requests with MockMvc and checks the responses.
 * Only the web layer starts (no server, MongoDB or Kafka), and CareLogService is a fake.
 * The X-User-* headers are set by hand here; in the running app the gateway adds them.
 */
@WebMvcTest(CareLogController.class)
class CareLogControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private CareLogService careLogService;
    // CareLogServiceApplication asks for the repository, so the web-only test context needs a fake one
    @MockitoBean private CareLogRepository careLogRepository;

    @Test
    void deleteAllCareLogs_endpointNoLongerExists() throws Exception {
        // Act + Assert: /api/carelog only supports GET and POST now, so DELETE is "method not allowed"
        mockMvc.perform(delete("/api/carelog"))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(careLogService, careLogRepository);
    }

    @Test
    void createCareLog_recordsTheAuthorFromTheGatewayHeaders() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/api/carelog")
                        .header("X-User-Id", "kc-caregiver-1")
                        .header("X-User-Email", "caregiver@example.com")
                        .header("X-User-Title", "CAREGIVER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"FOOD\",\"description\":\"Ate half a bowl of oatmeal\"}"))
                .andExpect(status().isCreated());

        verify(careLogService).createCareLog(
                CareLogRequest.builder().category(Category.FOOD).description("Ate half a bowl of oatmeal").build(),
                "kc-caregiver-1", "caregiver@example.com");
    }

    @Test
    void getCareLogs_withoutDays_returnsEveryLog() throws Exception {
        mockMvc.perform(get("/api/carelog"))
                .andExpect(status().isOk());

        verify(careLogService).getAllCareLogs();
        verify(careLogService, never()).getCareLogsFromLastDays(anyInt());
    }

    @Test
    void getCareLogs_withDays_returnsOnlyRecentLogs() throws Exception {
        // Arrange
        when(careLogService.getCareLogsFromLastDays(30)).thenReturn(List.of(
                CareLogResponse.builder().id("log-1").category(Category.FOOD).description("Toast").build()));

        // Act + Assert
        mockMvc.perform(get("/api/carelog").param("days", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("log-1"));

        verify(careLogService, never()).getAllCareLogs();
    }

    @Test
    void getCareLogs_withDaysOutOfRange_isRejected() throws Exception {
        mockMvc.perform(get("/api/carelog").param("days", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/carelog").param("days", "366"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(careLogService);
    }

    @Test
    void createCareLog_byAManager_isForbidden() throws Exception {
        // Act + Assert: managers read every log but don't write them
        mockMvc.perform(post("/api/carelog")
                        .header("X-User-Id", "kc-manager-1")
                        .header("X-User-Title", "MANAGER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"FOOD\",\"description\":\"Ate half a bowl of oatmeal\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(careLogService);
    }

    @Test
    void createCareLog_withoutAUserType_isRejected() throws Exception {
        // Act + Assert: only caregivers write logs, so a missing title isn't let through either
        mockMvc.perform(post("/api/carelog")
                        .header("X-User-Id", "kc-caregiver-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"FOOD\",\"description\":\"Ate half a bowl of oatmeal\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(careLogService);
    }

    @Test
    void createCareLog_withoutAUser_isRejected() throws Exception {
        // Act + Assert: no X-User-Id means the gateway didn't see a logged-in user
        mockMvc.perform(post("/api/carelog")
                        .header("X-User-Title", "CAREGIVER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"FOOD\",\"description\":\"Ate half a bowl of oatmeal\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(careLogService);
    }
}

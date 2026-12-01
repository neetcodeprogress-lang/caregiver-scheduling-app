package com.caregiver.carelogservice.controller;

import com.caregiver.carelogservice.repository.CareLogRepository;
import com.caregiver.carelogservice.service.CareLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for CareLogController: sends fake HTTP requests with MockMvc and checks the responses.
 * Only the web layer starts (no server, MongoDB or Kafka), and CareLogService is a fake.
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
}

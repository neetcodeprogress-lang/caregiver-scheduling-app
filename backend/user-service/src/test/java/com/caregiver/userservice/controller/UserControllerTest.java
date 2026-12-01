package com.caregiver.userservice.controller;

import com.caregiver.userservice.dto.UserResponse;
import com.caregiver.userservice.model.Title;
import com.caregiver.userservice.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for UserController: sends fake HTTP requests with MockMvc and checks the responses.
 * Only the web layer starts (no server or database), and UserService is a fake.
 * The X-User-* headers are set by hand here; in the running app the gateway adds them.
 */
@WebMvcTest(UserController.class)
class UserControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private UserService userService;

    @Test
    void getAllUsers_asManager_returnsUsers() throws Exception {
        // Arrange
        when(userService.getAllUsers()).thenReturn(List.of(UserResponse.builder()
                .id(7).keycloakId("kc-caregiver-1").email("caregiver1@example.com")
                .title(Title.CAREGIVER).build()));

        // Act + Assert
        mockMvc.perform(get("/api/user").header("X-User-Title", "MANAGER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("caregiver1@example.com"));
    }

    @Test
    void getAllUsers_asCaregiver_returns403() throws Exception {
        // Act + Assert: caregivers can't list everyone's emails and phone numbers
        mockMvc.perform(get("/api/user").header("X-User-Title", "CAREGIVER"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Only Managers can view all users"));

        verifyNoInteractions(userService);
    }

    @Test
    void deleteAllUsers_endpointNoLongerExists() throws Exception {
        // Act + Assert: /api/user only supports GET now, so DELETE is "method not allowed"
        mockMvc.perform(delete("/api/user").header("X-User-Title", "MANAGER"))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(userService);
    }

    @Test
    void createUser_endpointNoLongerExists() throws Exception {
        // Act + Assert: users are only created from their Keycloak token (GET /api/user/profile),
        // so a client can't make up its own keycloakId or title
        mockMvc.perform(post("/api/user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"keycloakId": "made-up", "email": "x@example.com", "title": "MANAGER"}
                                """))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(userService);
    }
}

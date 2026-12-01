package com.caregiver.userservice.service;

import com.caregiver.userservice.dto.UserResponse;
import com.caregiver.userservice.model.Title;
import com.caregiver.userservice.model.User;
import com.caregiver.userservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for UserService. The real database is replaced by a fake repository (a Mockito "mock").
 *
 *   when(x).thenReturn(y)  ->  "when the service calls x, give it y"
 *   any(User.class)        ->  "any User"
 *   ArgumentCaptor         ->  "catch the object the service passed to a fake, so we can check its fields"
 *                              (wrapped in the savedUser() helper at the bottom)
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String KEYCLOAK_ID = "kc-caregiver-1";

    @Mock private UserRepository userRepo;           // fake database
    @InjectMocks private UserService userService;    // real service, built with the fake above

    @Test
    void syncAndGetUser_existingUser_returnsIt() {
        // Arrange
        User existing = User.builder().id(1).keycloakId(KEYCLOAK_ID).email("cg@example.com").title(Title.CAREGIVER).build();
        when(userRepo.findByKeycloakId(KEYCLOAK_ID)).thenReturn(Optional.of(existing));

        // Act
        UserResponse result = userService.syncAndGetUser(KEYCLOAK_ID, "cg@example.com", "CAREGIVER", null);

        // Assert
        assertEquals(1, result.getId());
        assertEquals("cg@example.com", result.getEmail());
    }

    @Test
    void syncAndGetUser_firstLogin_savesNewUser() {
        // Arrange: user isn't in the database yet
        when(userRepo.findByKeycloakId(KEYCLOAK_ID)).thenReturn(Optional.empty());
        when(userRepo.save(any(User.class))).thenReturn(User.builder().id(5).keycloakId(KEYCLOAK_ID).build());

        // Act: the title arrives lower-case from the login token
        UserResponse result = userService.syncAndGetUser(KEYCLOAK_ID, "cg@example.com", "caregiver", "+15550001111");

        // Assert
        assertEquals(5, result.getId());

        User saved = savedUser();
        assertEquals(KEYCLOAK_ID, saved.getKeycloakId());
        assertEquals("cg@example.com", saved.getEmail());
        assertEquals(Title.CAREGIVER, saved.getTitle());
        assertEquals("+15550001111", saved.getPhoneNumber());
    }

    @Test
    void findByUserId_unknownUser_throwsNotFound() {
        // Arrange
        when(userRepo.findById(99)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> userService.findByUserId(99));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    /**
     * Returns the User that the service passed to userRepo.save(...), so a test can check its fields.
     *   1. Create a captor (a "catcher") for User objects.
     *   2. verify(...).save(captor.capture()) checks that save was called, and the captor keeps the User it was given.
     *   3. captor.getValue() hands that User back.
     */
    private User savedUser() {
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepo).save(captor.capture());
        return captor.getValue();
    }
}

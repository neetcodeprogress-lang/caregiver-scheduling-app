package com.caregiver.userservice.service;

import com.caregiver.userservice.dto.UserRequest;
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

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for UserService, with the repository mocked. */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String KEYCLOAK_ID = "kc-caregiver-1";

    @Mock private UserRepository userRepo;

    @InjectMocks private UserService userService;

    // ---------- syncAndGetUser (called on every login) ----------

    @Test
    void syncAndGetUser_userAlreadyExists_returnsItWithoutSaving() {
        // Arrange
        User existing = user(1, KEYCLOAK_ID, "cg@example.com", Title.CAREGIVER);
        when(userRepo.findByKeycloakId(KEYCLOAK_ID)).thenReturn(Optional.of(existing));

        // Act
        UserResponse result = userService.syncAndGetUser(KEYCLOAK_ID, "cg@example.com", "CAREGIVER", null);

        // Assert
        assertThat(result.getId()).isEqualTo(1);
        assertThat(result.getEmail()).isEqualTo("cg@example.com");
        verify(userRepo, never()).save(any());
    }

    @Test
    void syncAndGetUser_firstLogin_createsUserFromTokenValues() {
        // Arrange
        when(userRepo.findByKeycloakId(KEYCLOAK_ID)).thenReturn(Optional.empty());
        when(userRepo.save(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setId(5); // the database would assign the id
            return saved;
        });

        // Act: the title arrives lower-case from the token
        UserResponse result = userService.syncAndGetUser(KEYCLOAK_ID, "cg@example.com", "caregiver", "+15550001111");

        // Assert
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepo).save(saved.capture());
        assertThat(saved.getValue().getKeycloakId()).isEqualTo(KEYCLOAK_ID);
        assertThat(saved.getValue().getEmail()).isEqualTo("cg@example.com");
        assertThat(saved.getValue().getTitle()).isEqualTo(Title.CAREGIVER);
        assertThat(saved.getValue().getPhoneNumber()).isEqualTo("+15550001111");
        assertThat(result.getId()).isEqualTo(5);
    }

    @Test
    void syncAndGetUser_firstLoginWithoutTitle_createsUserWithNullTitle() {
        // Arrange
        when(userRepo.findByKeycloakId(KEYCLOAK_ID)).thenReturn(Optional.empty());
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        UserResponse result = userService.syncAndGetUser(KEYCLOAK_ID, "new@example.com", null, null);

        // Assert
        assertThat(result.getTitle()).isNull();
    }

    @Test
    void syncAndGetUser_unknownTitle_throwsIllegalArgument() {
        // Documents current behaviour: an unexpected user-type claim is not handled,
        // so Title.valueOf throws and the request fails with a 500.
        // Arrange
        when(userRepo.findByKeycloakId(KEYCLOAK_ID)).thenReturn(Optional.empty());

        // Act
        Throwable thrown = catchThrowable(() -> userService.syncAndGetUser(KEYCLOAK_ID, "x@example.com", "NURSE", null));

        // Assert
        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
        verify(userRepo, never()).save(any());
    }

    // ---------- findByUserId ----------

    @Test
    void findByUserId_existingUser_returnsIt() {
        // Arrange
        when(userRepo.findById(1)).thenReturn(Optional.of(user(1, KEYCLOAK_ID, "cg@example.com", Title.CAREGIVER)));

        // Act
        UserResponse result = userService.findByUserId(1);

        // Assert
        assertThat(result).isEqualTo(UserResponse.builder()
                .id(1).keycloakId(KEYCLOAK_ID).email("cg@example.com").title(Title.CAREGIVER)
                .build());
    }

    @Test
    void findByUserId_unknownUser_throwsNotFound() {
        // Arrange
        when(userRepo.findById(99)).thenReturn(Optional.empty());

        // Act
        Throwable thrown = catchThrowable(() -> userService.findByUserId(99));

        // Assert
        assertThat(thrown).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    // ---------- other ----------

    @Test
    void getAllUsers_mapsEveryUser() {
        // Arrange
        when(userRepo.findAll()).thenReturn(List.of(
                user(1, "kc-1", "a@example.com", Title.MANAGER),
                user(2, "kc-2", "b@example.com", Title.CAREGIVER)));

        // Act
        List<UserResponse> result = userService.getAllUsers();

        // Assert
        assertThat(result).extracting(UserResponse::getEmail).containsExactly("a@example.com", "b@example.com");
    }

    @Test
    void createUser_savesFieldsFromTheRequest() {
        // Arrange
        UserRequest request = UserRequest.builder()
                .keycloakId(KEYCLOAK_ID).email("cg@example.com").title(Title.CAREGIVER).phoneNumber("+15550001111")
                .build();

        // Act
        userService.createUser(request);

        // Assert
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepo).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("cg@example.com");
        assertThat(saved.getValue().getTitle()).isEqualTo(Title.CAREGIVER);
        assertThat(saved.getValue().getPhoneNumber()).isEqualTo("+15550001111");
        // Note: keycloakId is NOT copied from the request, but the column is NOT NULL.
        // The integration tests will show whether this endpoint can ever save a user.
        assertThat(saved.getValue().getKeycloakId()).isNull();
    }

    // ---------- helpers ----------

    private static User user(int id, String keycloakId, String email, Title title) {
        return User.builder().id(id).keycloakId(keycloakId).email(email).title(title).build();
    }
}

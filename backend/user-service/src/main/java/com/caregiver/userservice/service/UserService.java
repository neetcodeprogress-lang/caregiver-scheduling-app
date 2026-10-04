package com.caregiver.userservice.service;

import com.caregiver.userservice.dto.UserRequest;
import com.caregiver.userservice.dto.UserResponse;
import com.caregiver.userservice.model.Title;
import com.caregiver.userservice.model.User;
import com.caregiver.userservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepo;

    public void createUser(UserRequest userRequest) {
        User user = User.builder()
                .email(userRequest.getEmail())
                .title(userRequest.getTitle())
                .phoneNumber(userRequest.getPhoneNumber())
                .build();

        userRepo.save(user);
        log.info("User {} was saved", user.getId());
        //TODO Remove below log
        log.info("phone number userRequest in userService: {}", userRequest.getPhoneNumber());
    }

    //sync user from keycloak(create user from keycloak registration)
    @Transactional
    public UserResponse syncAndGetUser(String keycloakId, String email, String titleStr, String phone) {
        User user = userRepo.findByKeycloakId(keycloakId)
                .orElseGet(() -> {
                    log.info("Create new user with Keycloak id: {}", keycloakId);

                    //map it to enum
                    Title title;
                    if(titleStr != null) {
                        title = Title.valueOf(titleStr.toUpperCase());
                    } else {
                        title = null;
                    }

                    User newUser = User.builder()
                            .keycloakId(keycloakId)
                            .email(email)
                            .title(title)
                            .phoneNumber(phone)
                            .build();
                    return userRepo.save(newUser);
                });

        return mapToUserResponse(user);
    }

    public List<UserResponse> getAllUsers() {
        List<User> users = userRepo.findAll();
        return users.stream().map(this::mapToUserResponse).toList();
    }

    @Transactional(readOnly=true)
    public UserResponse findByUserId(Integer userId) {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        return mapToUserResponse(user);
    }

    //for testing
    public void deleteAllUsers() {
        userRepo.deleteAll();
    }


    //map to dto
    private UserResponse mapToUserResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .keycloakId(user.getKeycloakId())
                .email(user.getEmail())
                .title(user.getTitle())
                .phoneNumber(user.getPhoneNumber())
                .build();
    }
}

package com.caregiver.userservice.controller;

import com.caregiver.userservice.dto.UserRequest;
import com.caregiver.userservice.dto.UserResponse;
import com.caregiver.userservice.exceptions.UserForbiddenException;
import com.caregiver.userservice.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void createUser(@RequestBody UserRequest userRequest) {
        userService.createUser(userRequest);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<UserResponse> getAllUsers(@RequestHeader("X-User-Title") String title) {
        // X-User-Title is set by the gateway from the Keycloak token, so it can be trusted here
        if (!"MANAGER".equalsIgnoreCase(title)) {
            throw new UserForbiddenException("Only Managers can view all users");
        }
        return userService.getAllUsers();
    }

    @GetMapping("/{userId}")
    @ResponseStatus(HttpStatus.OK)
    public UserResponse doesUserExist(@PathVariable Integer userId) {
        return userService.findByUserId(userId);
    }

    @GetMapping("/profile")
    public UserResponse getMyProfile(
            @RequestHeader("X-User-Id") String kId,
            @RequestHeader("X-User-Email") String email,
            @RequestHeader(value = "X-User-Title", required = false) String title,
            @RequestHeader(value = "X-User-Phone", required = false) String phone) {

        return userService.syncAndGetUser(kId, email, title, phone);
    }



}

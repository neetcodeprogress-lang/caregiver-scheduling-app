package com.caregiver.userservice.controller;

import com.caregiver.userservice.dto.UserResponse;
import com.caregiver.userservice.model.User;
import com.caregiver.userservice.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    //post

    //get - maybe save for later? unless need to get all users

    // Create User


    //possibly a fallbackmethod? Or not yet because not doing circuitbreaker
    //stuff yet?

    private UserResponse mapToUserResponse(User u) {
        return UserResponse.builder()
                .id(u.getId())
                .username(u.getUsername())
                .title(u.getTitle())
                .build();
    }


}

package com.caregiver.userservice.controller;

import com.caregiver.userservice.dto.UserRequest;
import com.caregiver.userservice.dto.UserResponse;
import com.caregiver.userservice.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor

@CrossOrigin(origins = "http://localhost:3001")
public class UserController {

    private final UserService userService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void createUser(@RequestBody UserRequest userRequest) {
        userService.createUser(userRequest);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<UserResponse> getAllUsers() {
        return userService.getAllUsers();
    }

    //possibly a fallbackmethod? Or not yet because not doing circuitbreaker
    //stuff yet?

    @GetMapping("/{userId}")
    @ResponseStatus(HttpStatus.OK)
    public UserResponse doesUserExist(@PathVariable Integer userId) {
        return userService.findByUserId(userId);
    }

//    private UserResponse mapToUserResponse(User u) {
//        return UserResponse.builder()
//                .id(u.getId())
//                .username(u.getUsername())
//                .title(u.getTitle())
//                .build();
//    }


}

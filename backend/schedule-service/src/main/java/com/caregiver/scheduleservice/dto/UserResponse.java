package com.caregiver.scheduleservice.dto;

import com.caregiver.scheduleservice.dto.Title;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserResponse {

    private Integer id;
    private String keycloakId;


    private String email;

    private Title title;

    private String phoneNumber;

}


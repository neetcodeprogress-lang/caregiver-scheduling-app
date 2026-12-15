package com.caregiver.carelogservice.dto;

import com.caregiver.carelogservice.model.Category;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CareLogResponse {
    private String id;
    private Category category; // medication, food, sleep, restroom, etc
    private String description;
    private String authorKeycloakId;
    private String authorEmail;
    private Instant createdAt;
    private Instant modifiedAt;
}

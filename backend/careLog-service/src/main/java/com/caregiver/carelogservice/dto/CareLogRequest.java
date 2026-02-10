package com.caregiver.carelogservice.dto;

import com.caregiver.carelogservice.model.Category;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CareLogRequest {
    private Category category;
    private String description;
}

package com.caregiver.aiservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalTime;

/** Coverage hours on one day that neither the existing shifts nor the suggestions cover. */
public record CoverageGap(LocalDate date,
                          @JsonFormat(pattern = "HH:mm") LocalTime start,
                          @JsonFormat(pattern = "HH:mm") LocalTime end) {
}

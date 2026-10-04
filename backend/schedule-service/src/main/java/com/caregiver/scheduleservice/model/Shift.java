package com.caregiver.scheduleservice.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Builder
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Shift {
    // represents when a caregiver is scheduled

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Integer id;
    @Column(nullable = false)
    private Integer userId;

    private String keycloakId;
    private LocalDate date;
    private LocalTime start;
    private LocalTime end;

}

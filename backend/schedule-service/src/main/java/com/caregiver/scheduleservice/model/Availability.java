package com.caregiver.scheduleservice.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.*;
import lombok.*;

import java.time.DayOfWeek;
import java.time.LocalTime;

@Entity
@Builder
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Availability {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Integer id;
    private Integer userId;

    @Column(nullable = false)
    private String keycloakId;

    @Enumerated(EnumType.STRING)
    private DayOfWeek day;
    private LocalTime start;
    private LocalTime end;

}

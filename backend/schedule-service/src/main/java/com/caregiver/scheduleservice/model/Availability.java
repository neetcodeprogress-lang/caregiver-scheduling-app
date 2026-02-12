package com.caregiver.scheduleservice.model;

import jakarta.persistence.*;

import java.time.LocalTime;

@Entity
public class Availability {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Integer id;

    private Integer caregiverId;

    @Enumerated(EnumType.STRING)
    private GeneralDay day;

    private LocalTime start;

    private LocalTime end;

}

package com.caregiver.userservice.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Builder
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(unique = true, nullable = false)
    private String keycloakId;

    @Column(unique = true)
    private String email;

    @Enumerated(EnumType.STRING)
    private Title title;

    // not used for notifications any more (those are emailed); kept from the Keycloak phone-number attribute
    private String phoneNumber;


}

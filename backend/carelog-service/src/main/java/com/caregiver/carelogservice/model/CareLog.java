package com.caregiver.carelogservice.model;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(value = "careLog") // Map POJO to MongoDB document
@AllArgsConstructor
@NoArgsConstructor
@Builder
//Note: This class isn't a jpa entity, so we can use @Data here
@Data // lombok convenience annotation; toString, equalsandhashcode, getter, setter, requiredargsconstructor
public class CareLog {

    @Id
    private String id;
    private Category category; // medication, food, sleep, restroom, etc
    private String description;

    // Who wrote the log: the Keycloak user id and email from the gateway's X-User-* headers.
    // Logs saved before this field existed have no author (null).
    private String authorKeycloakId;
    private String authorEmail;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant modifiedAt;

    //maybe later have a field for the person being taken care of, like careRecipient
}

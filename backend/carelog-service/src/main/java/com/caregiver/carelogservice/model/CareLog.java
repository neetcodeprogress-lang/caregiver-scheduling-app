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

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant modifiedAt;

    //maybe later have a log that determines who wrote it, like caregiverId
    //same for the person being taken care of, like careRecipient
}

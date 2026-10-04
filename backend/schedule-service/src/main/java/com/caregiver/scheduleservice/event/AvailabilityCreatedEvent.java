package com.caregiver.scheduleservice.event;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AvailabilityCreatedEvent {
    //removed because planning on doing batch; which would have many ids(a batch 👍 )
//    private Integer availabilityId;
    private String keycloakId;
}
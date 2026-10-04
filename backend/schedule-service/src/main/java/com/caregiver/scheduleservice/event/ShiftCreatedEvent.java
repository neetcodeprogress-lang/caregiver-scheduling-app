package com.caregiver.scheduleservice.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ShiftCreatedEvent {
    private Integer shiftId;
    private String phoneNumber;
}

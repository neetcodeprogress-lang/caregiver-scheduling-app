package com.caregiver.notificationservice;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;

@SpringBootApplication
@Slf4j
@KafkaListener(topics="notificationTopic", groupId="notificationId")
public class NotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }

//    @KafkaListener(topics="notificationTopic")
    @KafkaHandler
    public void handleShift(ShiftCreatedEvent shiftCreatedEvent) {
        log.info("Shift has been created - {}", shiftCreatedEvent.getShiftId());
    }
//    @KafkaListener(topics="notificationTopic")
    @KafkaHandler
    public void handleAvailability(AvailabilityCreatedEvent availabilityCreatedEvent) {
        log.info("Availability has been created - {}", availabilityCreatedEvent.getAvailabilityId());
    }

    @KafkaHandler
    public void handleCareLog(CareLogCreatedEvent careLogCreatedEvent) {
        log.info("Care Log has been created - {} ", careLogCreatedEvent.getCareLogId());
    }

    //default handler
    @KafkaHandler(isDefault=true)
    public void unknown(Object object) {
        log.warn("Received unknown event type: {}", object.getClass().getName());
    }
}

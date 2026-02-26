package com.caregiver.notificationservice;

import com.caregiver.notificationservice.service.SmsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;

@SpringBootApplication
@Slf4j
@RequiredArgsConstructor
@KafkaListener(topics="notificationTopic", groupId="notificationId")
public class NotificationServiceApplication {

    private final SmsService smsService;

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }

//    @KafkaListener(topics="notificationTopic")
    @KafkaHandler
    public void handleShift(ShiftCreatedEvent shiftCreatedEvent) {
        log.info("Shift has been created - {}", shiftCreatedEvent.getShiftId());

//        //TWILIO SEND SMS
        String userPhone = shiftCreatedEvent.getPhoneNumber();
        if(userPhone != null && !userPhone.isBlank()) {
            //user phone is provided, send sms notification
            String message = "Shift " + shiftCreatedEvent.getShiftId() + " has been created";
            smsService.sendSms(userPhone, message);
        } else {
            log.info("SMS not sent - no phone number provided");
        }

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

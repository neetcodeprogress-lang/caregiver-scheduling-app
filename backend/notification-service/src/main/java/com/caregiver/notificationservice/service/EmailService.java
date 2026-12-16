package com.caregiver.notificationservice.service;

import com.caregiver.notificationservice.ShiftCreatedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

// Emails caregivers about new shifts. The SMTP server is set by the spring.mail.* properties
// (Mailpit locally, a real provider on the homelab)
@Service
@Slf4j
public class EmailService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final JavaMailSender mailSender;
    private final String from;

    public EmailService(JavaMailSender mailSender, @Value("${notification.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    public void sendShiftCreated(ShiftCreatedEvent event) {
        if (event.getEmail() == null || event.getEmail().isBlank()) {
            log.info("Shift {}: no email address, email not sent", event.getShiftId());
            return;
        }

        String date = event.getDate().format(DATE);
        String time = event.getStart().format(TIME) + " to " + event.getEnd().format(TIME);

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(event.getEmail());
        message.setSubject("New shift on " + date);
        message.setText("You have been scheduled for a shift on " + date + ", " + time + ".");

        // A failed send is logged, not thrown: throwing would make Kafka retry the event over and over
        try {
            mailSender.send(message);
            log.info("Shift {}: email sent", event.getShiftId());
        } catch (MailException e) {
            log.error("Shift {}: email could not be sent", event.getShiftId(), e);
        }
    }
}

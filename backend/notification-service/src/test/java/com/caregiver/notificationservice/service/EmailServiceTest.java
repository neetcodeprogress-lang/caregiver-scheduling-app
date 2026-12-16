package com.caregiver.notificationservice.service;

import com.caregiver.notificationservice.ShiftCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for EmailService. The SMTP server is replaced by a fake JavaMailSender (a Mockito mock),
 * so nothing is really sent: the tests catch the message the service hands to it and check its fields.
 */
@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    private static final String FROM = "caregiver-app@example.com";
    private static final LocalDate A_MONDAY = LocalDate.of(2026, 12, 7);

    @Mock private JavaMailSender mailSender;

    private EmailService emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailService(mailSender, FROM);
    }

    @Test
    void sendShiftCreated_emailsTheCaregiverWithDateAndTimes() {
        emailService.sendShiftCreated(shift("cg@example.com"));

        SimpleMailMessage sent = sentMessage();
        assertEquals(FROM, sent.getFrom());
        assertArrayEquals(new String[]{"cg@example.com"}, sent.getTo());
        assertEquals("New shift on Monday, December 7, 2026", sent.getSubject());
        assertEquals("You have been scheduled for a shift on Monday, December 7, 2026, 09:00 to 17:30.",
                sent.getText());
    }

    @Test
    void sendShiftCreated_noEmailAddress_sendsNothing() {
        emailService.sendShiftCreated(shift(null));
        emailService.sendShiftCreated(shift(" "));

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendShiftCreated_smtpFails_doesNotThrow() {
        // Throwing would make Kafka retry the same event, so a failed send is only logged
        doThrow(new MailSendException("SMTP server down")).when(mailSender).send(any(SimpleMailMessage.class));

        assertDoesNotThrow(() -> emailService.sendShiftCreated(shift("cg@example.com")));
    }

    private static ShiftCreatedEvent shift(String email) {
        return new ShiftCreatedEvent(5, email, A_MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 30));
    }

    private SimpleMailMessage sentMessage() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }
}

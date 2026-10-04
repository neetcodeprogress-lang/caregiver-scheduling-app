package com.caregiver.notificationservice.service;

import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SmsService {
    @Value("${TWILIO_ACCOUNT_SID}")
    private String accountSid;

    @Value("${TWILIO_AUTH_TOKEN}")
    private String authToken;

    @Value("${TWILIO_PHONE_NUMBER}")
    private String fromNumber;

    @PostConstruct // run immediately after bean creation but b4 bean is in service
    //guarantees that accountSid and authToken are fully loaded before calling Twilio.init()
    public void init() {
        Twilio.init(accountSid, authToken);
    }

    public void sendSms(String toNumber, String body) {
        Message.creator(
                new PhoneNumber(toNumber),
                new PhoneNumber(fromNumber),
                body
        ).create();
    }
}

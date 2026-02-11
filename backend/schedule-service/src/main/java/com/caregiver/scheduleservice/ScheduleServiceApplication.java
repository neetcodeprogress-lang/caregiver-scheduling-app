package com.caregiver.scheduleservice;

import com.caregiver.scheduleservice.repository.ScheduleRepository;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ScheduleServiceApplication {

    public static void main(String[] args) {

        SpringApplication.run(ScheduleServiceApplication.class, args);
    }
}

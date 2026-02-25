package com.caregiver.carelogservice;

import com.caregiver.carelogservice.repository.CareLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@RequiredArgsConstructor
public class CareLogServiceApplication {

    private final CareLogRepository careLogRepository;

    public static void main(String[] args) {
        SpringApplication.run(CareLogServiceApplication.class, args);
    }



}


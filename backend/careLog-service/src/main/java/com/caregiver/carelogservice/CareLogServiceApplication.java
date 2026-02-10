package com.caregiver.carelogservice;


import com.caregiver.carelogservice.model.CareLog;
import com.caregiver.carelogservice.repository.CareLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@RequiredArgsConstructor
public class CareLogServiceApplication {

    private final CareLogRepository careLogRepository;

    public static void main(String[] args) {
        SpringApplication.run(CareLogServiceApplication.class, args);
    }

//    @Override
//    public void run(String... args) {
//        if (careLogRepository.count() < 1) {
//            CareLog careLog = new CareLog();
//            //setter stuff
//
//            careLogRepository.save(careLog);
//        }
//    }
}

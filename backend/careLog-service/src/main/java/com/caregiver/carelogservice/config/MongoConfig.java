package com.caregiver.carelogservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

@Configuration
@EnableMongoAuditing // fix null Instant obj values in CareLog
public class MongoConfig {
}

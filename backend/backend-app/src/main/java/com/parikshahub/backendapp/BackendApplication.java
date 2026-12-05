package com.parikshahub.backendapp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * The one and only entry point for the whole backend. scanBasePackages
 * covers com.parikshahub, which is the shared prefix of every module
 * (common-lib, application-service, allocation-service,
 * scoring-results-service, notify-service, simulators) - so every
 * @Component, @Service, @Repository and @RestController from all of them is
 * picked up here, in this single Spring context, on this single port.
 *
 * @EnableScheduling drives every module's scheduled work in this one process:
 * common-lib's EventPoller (now handling every topic from every domain, in
 * one shared broker.events table, since there's only one EventPoller bean
 * total instead of one per service) and notify-service's SmsRateLimiter.
 */
@SpringBootApplication(scanBasePackages = "com.parikshahub")
@EnableScheduling
public class BackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(BackendApplication.class, args);
    }
}

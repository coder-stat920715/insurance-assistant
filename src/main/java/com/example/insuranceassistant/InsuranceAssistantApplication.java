package com.example.insuranceassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
public class InsuranceAssistantApplication {
    public static void main(String[] args) {
        SpringApplication.run(InsuranceAssistantApplication.class, args);
    }
}

package com.example.inference;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class InferenceApplication {

    public static void main(String[] args) {
        // Spring Boot is the orchestration layer between the browser and the mock AI backend.
        SpringApplication.run(InferenceApplication.class, args);
    }
}

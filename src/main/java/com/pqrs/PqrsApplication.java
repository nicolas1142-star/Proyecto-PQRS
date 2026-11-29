package com.pqrs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PqrsApplication {
    public static void main(String[] args) {
        SpringApplication.run(PqrsApplication.class, args);
    }
}

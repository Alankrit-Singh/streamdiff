package com.streamdiff;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class StreamdiffApplication {

    public static void main(String[] args) {
        SpringApplication.run(StreamdiffApplication.class, args);
    }
}

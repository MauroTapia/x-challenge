package com.xchallenge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class XChallengeApplication {

    public static void main(String[] args) {
        SpringApplication.run(XChallengeApplication.class, args);
    }
}

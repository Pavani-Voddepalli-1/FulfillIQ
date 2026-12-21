package com.fulfilliq;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FulfillIqApplication {

    public static void main(String[] args) {
        SpringApplication.run(FulfillIqApplication.class, args);
    }
}

package com.artisan.cafe;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CafeBeApplication {

    public static void main(String[] args) {
        SpringApplication.run(CafeBeApplication.class, args);
    }
}

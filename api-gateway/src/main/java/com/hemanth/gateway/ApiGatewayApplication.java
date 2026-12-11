package com.hemanth.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * API Gateway: clients talk only to port 8080. Routes (see application.yml) forward each
 * path to a service found through Eureka ("lb://" = load-balanced by service name).
 */
@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}

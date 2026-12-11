package com.hemanth.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Listens to the "order-events" Kafka topic. The order service never calls this service
 * directly: if notifications are slow or down, orders still go through, and the messages wait
 * in Kafka until this service catches up.
 */
@SpringBootApplication
public class NotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}

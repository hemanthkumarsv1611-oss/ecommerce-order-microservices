package com.hemanth.order.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Message sent to the Kafka topic "order-events" whenever an order is confirmed, rejected or
 * cancelled. It is sent as JSON, so the notification service only needs a class with the same
 * fields, not a shared library: the services stay independent.
 */
public record OrderEvent(Long orderId, String customerEmail, String status, BigDecimal totalAmount,
                         String message, LocalDateTime occurredAt) {
}

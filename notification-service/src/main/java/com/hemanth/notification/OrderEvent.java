package com.hemanth.notification;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Same fields as the order service's event. Read from JSON, so no shared code is needed. */
public record OrderEvent(Long orderId, String customerEmail, String status, BigDecimal totalAmount,
                         String message, LocalDateTime occurredAt) {
}

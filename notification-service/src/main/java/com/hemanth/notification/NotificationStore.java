package com.hemanth.notification;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Keeps the latest notifications in memory (thread-safe, because Kafka listener threads write
 * while web request threads read). A real system would store them in a database.
 */
@Component
public class NotificationStore {

    public record Notification(long id, Long orderId, String recipient, String status, String message,
                               LocalDateTime receivedAt) {
    }

    private static final int MAX_SIZE = 500;

    private final Deque<Notification> notifications = new ConcurrentLinkedDeque<>();
    private final AtomicLong ids = new AtomicLong();

    public Notification add(OrderEvent event) {
        Notification n = new Notification(ids.incrementAndGet(), event.orderId(), event.customerEmail(),
                event.status(), event.message(), LocalDateTime.now());
        notifications.addFirst(n);
        while (notifications.size() > MAX_SIZE) {
            notifications.pollLast();
        }
        return n;
    }

    public List<Notification> all() {
        return List.copyOf(notifications);
    }

    public List<Notification> forRecipient(String email) {
        return notifications.stream().filter(n -> n.recipient().equalsIgnoreCase(email)).toList();
    }
}

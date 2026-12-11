package com.hemanth.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderEventListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventListener.class);

    private final NotificationStore store;

    public OrderEventListener(NotificationStore store) {
        this.store = store;
    }

    /**
     * Called by Spring Kafka for every message on the topic. The JSON is turned into an
     * OrderEvent by the JsonDeserializer configured in application.yml.
     */
    @KafkaListener(topics = "${app.kafka.order-topic}", groupId = "notification-service")
    public void onOrderEvent(OrderEvent event) {
        store.add(event);
        // A real service would send an email or SMS here
        log.info("[email] to={} order=#{} status={} message={}", event.customerEmail(), event.orderId(),
                event.status(), event.message());
    }
}

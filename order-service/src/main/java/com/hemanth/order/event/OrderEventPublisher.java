package com.hemanth.order.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends order events to Kafka, but only AFTER the order has been committed to the database.
 *
 * If the event were sent first and the database save then failed, the notification service
 * would tell the customer about an order that does not exist. Listening with
 * phase = AFTER_COMMIT avoids that.
 */
@Component
public class OrderEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);

    private final KafkaTemplate<String, OrderEvent> kafkaTemplate;
    private final String topic;

    public OrderEventPublisher(KafkaTemplate<String, OrderEvent> kafkaTemplate,
                               @Value("${app.kafka.order-topic}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(OrderEvent event) {
        // The order id is the message key, so all events of one order land on the same partition, in order
        kafkaTemplate.send(topic, String.valueOf(event.orderId()), event)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Could not publish event for order {}", event.orderId(), error);
                    } else {
                        log.info("Published {} event for order {}", event.status(), event.orderId());
                    }
                });
    }
}

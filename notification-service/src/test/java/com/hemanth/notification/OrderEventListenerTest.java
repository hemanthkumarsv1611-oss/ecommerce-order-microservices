package com.hemanth.notification;

import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.Map;

import static org.awaitility.Awaitility.await;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Starts a real Kafka broker inside the test (@EmbeddedKafka), publishes an order event exactly as
 * the order service does (plain JSON, no type headers), and checks the listener picks it up.
 */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"})
@EmbeddedKafka(partitions = 1, topics = "order-events")
@AutoConfigureMockMvc
class OrderEventListenerTest {

    @Autowired
    private EmbeddedKafkaBroker broker;
    @Autowired
    private NotificationStore store;
    @Autowired
    private MockMvc mockMvc;

    /** A JSON string producer, like a different service written in any language would be. */
    private KafkaTemplate<String, String> rawProducer() {
        Map<String, Object> config = Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(config));
    }

    @Test
    void orderEventFromKafkaBecomesANotification() throws Exception {
        String json = """
                {"orderId":42,"customerEmail":"priya@example.com","status":"CONFIRMED",
                 "totalAmount":56197.00,"message":"Your order is confirmed.","occurredAt":"2026-12-08T10:15:30"}
                """;
        rawProducer().send("order-events", "42", json).get();

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(store.forRecipient("priya@example.com"))
                        .anySatisfy(n -> {
                            assertThat(n.orderId()).isEqualTo(42L);
                            assertThat(n.status()).isEqualTo("CONFIRMED");
                        }));

        mockMvc.perform(get("/api/notifications").param("email", "priya@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderId").value(42))
                .andExpect(jsonPath("$[0].message").value("Your order is confirmed."));
    }

    @Test
    void malformedMessageIsSkippedAndListenerKeepsWorking() throws Exception {
        KafkaTemplate<String, String> producer = rawProducer();
        producer.send("order-events", "bad", "this is not json").get();
        producer.send("order-events", "7", """
                {"orderId":7,"customerEmail":"after-bad@example.com","status":"REJECTED",
                 "totalAmount":0,"message":"Out of stock","occurredAt":"2026-12-08T11:00:00"}
                """).get();

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(store.forRecipient("after-bad@example.com")).hasSize(1));
    }
}

package com.truthstream.paymentservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truthstream.paymentservice.event.OrderCreatedEvent;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;

/**
 * End-to-end integration test using EmbeddedKafka: publishing an
 * OrderCreatedEvent to orders.created causes payment-service to consume it,
 * process the payment, and emit a PAID event on payments.processed.
 */
@SpringBootTest(properties = {"spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
		"truthstream.payment.processing-delay-ms=0"})
@EmbeddedKafka(partitions = 1, topics = {"orders.created", "payments.processed"})
@DirtiesContext
class PaymentServiceIntegrationTest {

	@Autowired
	private KafkaTemplate<String, String> kafkaTemplate;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private EmbeddedKafkaBroker embeddedKafkaBroker;

	@Test
	void consumingOrderCreated_publishesPaymentProcessedToKafka() throws Exception {
		UUID orderId = UUID.randomUUID();
		OrderCreatedEvent event = new OrderCreatedEvent(orderId, "embedded-customer", new BigDecimal("75.00"),
				"CREATED", Instant.now());

		try (KafkaConsumer<String, String> consumer = testConsumer()) {
			consumer.subscribe(List.of("payments.processed"));
			kafkaTemplate.send("orders.created", orderId.toString(), objectMapper.writeValueAsString(event)).get();

			await().atMost(Duration.ofSeconds(10))
					.untilAsserted(() -> assertThat(pollForPaidEvent(consumer, orderId.toString())).isTrue());
		}
	}

	private boolean pollForPaidEvent(KafkaConsumer<String, String> consumer, String orderId) {
		ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
		for (ConsumerRecord<String, String> record : records) {
			if (orderId.equals(record.key()) && record.value().contains("\"PAID\"")) {
				return true;
			}
		}
		return false;
	}

	private KafkaConsumer<String, String> testConsumer() {
		Map<String, Object> props = new HashMap<>();
		props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, embeddedKafkaBroker.getBrokersAsString());
		props.put(ConsumerConfig.GROUP_ID_CONFIG, "payment-it-" + UUID.randomUUID());
		props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
		props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		return new KafkaConsumer<>(props);
	}
}

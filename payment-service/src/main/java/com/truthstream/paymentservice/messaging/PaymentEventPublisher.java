package com.truthstream.paymentservice.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truthstream.paymentservice.event.PaymentProcessedEvent;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes PaymentProcessed events synchronously so the upstream consumer only
 * commits its offset after the broker acknowledges the downstream event.
 */
@Component
public class PaymentEventPublisher {

	private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);
	private static final long SEND_TIMEOUT_SECONDS = 5;

	private final KafkaTemplate<String, String> kafkaTemplate;
	private final ObjectMapper objectMapper;
	private final String paymentsProcessedTopic;

	public PaymentEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper,
			@Value("${truthstream.topics.payments-processed}") String paymentsProcessedTopic) {
		this.kafkaTemplate = kafkaTemplate;
		this.objectMapper = objectMapper;
		this.paymentsProcessedTopic = paymentsProcessedTopic;
	}

	public void publish(PaymentProcessedEvent event) {
		String payload = serialize(event);
		try {
			kafkaTemplate.send(paymentsProcessedTopic, event.orderId().toString(), payload).get(SEND_TIMEOUT_SECONDS,
					TimeUnit.SECONDS);
			log.info("orderId={} status=PAYMENT_PUBLISHED topic={} paymentId={}", event.orderId(),
					paymentsProcessedTopic, event.paymentId());
		} catch (Exception e) {
			throw new IllegalStateException("Failed to publish PaymentProcessed event for order " + event.orderId(), e);
		}
	}

	private String serialize(PaymentProcessedEvent event) {
		try {
			return objectMapper.writeValueAsString(event);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Failed to serialize PaymentProcessed event for order " + event.orderId(),
					e);
		}
	}
}

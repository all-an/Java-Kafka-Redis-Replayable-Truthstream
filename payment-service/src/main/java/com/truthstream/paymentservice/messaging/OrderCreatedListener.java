package com.truthstream.paymentservice.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truthstream.paymentservice.event.OrderCreatedEvent;
import com.truthstream.paymentservice.event.PaymentProcessedEvent;
import com.truthstream.paymentservice.service.PaymentProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * Consumes orders.created and acknowledges the offset only after the payment is
 * processed and the resulting payments.processed event is acknowledged by
 * Kafka.
 */
@Component
public class OrderCreatedListener {

	private static final Logger log = LoggerFactory.getLogger(OrderCreatedListener.class);

	private final ObjectMapper objectMapper;
	private final PaymentProcessor paymentProcessor;
	private final PaymentEventPublisher paymentEventPublisher;

	public OrderCreatedListener(ObjectMapper objectMapper, PaymentProcessor paymentProcessor,
			PaymentEventPublisher paymentEventPublisher) {
		this.objectMapper = objectMapper;
		this.paymentProcessor = paymentProcessor;
		this.paymentEventPublisher = paymentEventPublisher;
	}

	@KafkaListener(topics = "${truthstream.topics.orders-created}", groupId = "${spring.kafka.consumer.group-id}")
	public void onOrderCreated(String payload, Acknowledgment acknowledgment) {
		OrderCreatedEvent order = deserialize(payload);
		log.info("orderId={} status=RECEIVED_FOR_PAYMENT amount={}", order.orderId(), order.amount());
		PaymentProcessedEvent processed = paymentProcessor.process(order);
		paymentEventPublisher.publish(processed);
		acknowledgment.acknowledge();
	}

	private OrderCreatedEvent deserialize(String payload) {
		try {
			return objectMapper.readValue(payload, OrderCreatedEvent.class);
		} catch (JsonProcessingException e) {
			throw new IllegalArgumentException("Failed to deserialize OrderCreatedEvent payload", e);
		}
	}
}

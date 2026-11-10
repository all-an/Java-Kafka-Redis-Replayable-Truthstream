package com.truthstream.orderviewservice.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truthstream.orderviewservice.event.OrderCreatedEvent;
import com.truthstream.orderviewservice.event.PaymentProcessedEvent;
import com.truthstream.orderviewservice.service.OrderProjectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.AbstractConsumerSeekAware;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * Consumes orders.created and payments.processed into Redis and supports
 * rewinding all assigned partitions back to offset 0 when rebuilding the cache.
 */
@Component
public class OrderEventsListener extends AbstractConsumerSeekAware {

	private static final Logger log = LoggerFactory.getLogger(OrderEventsListener.class);

	private final ObjectMapper objectMapper;
	private final OrderProjectionService projectionService;

	public OrderEventsListener(ObjectMapper objectMapper, OrderProjectionService projectionService) {
		this.objectMapper = objectMapper;
		this.projectionService = projectionService;
	}

	@KafkaListener(id = "ordersCreatedViewListener", topics = "${truthstream.topics.orders-created}", groupId = "${spring.kafka.consumer.group-id}")
	public void onOrderCreated(String payload, Acknowledgment acknowledgment) {
		OrderCreatedEvent event = deserialize(payload, OrderCreatedEvent.class);
		projectionService.applyOrderCreated(event);
		acknowledgment.acknowledge();
	}

	@KafkaListener(id = "paymentsProcessedViewListener", topics = "${truthstream.topics.payments-processed}", groupId = "${spring.kafka.consumer.group-id}")
	public void onPaymentProcessed(String payload, Acknowledgment acknowledgment) {
		PaymentProcessedEvent event = deserialize(payload, PaymentProcessedEvent.class);
		projectionService.applyPaymentProcessed(event);
		acknowledgment.acknowledge();
	}

	public void replayAllPartitionsFromBeginning() {
		log.info("Seeking all assigned Kafka partitions back to offset 0 for cache rebuild");
		seekToBeginning();
	}

	private <T> T deserialize(String payload, Class<T> targetType) {
		try {
			return objectMapper.readValue(payload, targetType);
		} catch (JsonProcessingException e) {
			throw new IllegalArgumentException("Failed to deserialize " + targetType.getSimpleName(), e);
		}
	}
}

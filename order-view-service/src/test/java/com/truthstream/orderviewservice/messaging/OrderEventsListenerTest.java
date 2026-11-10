package com.truthstream.orderviewservice.messaging;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.truthstream.orderviewservice.event.OrderCreatedEvent;
import com.truthstream.orderviewservice.event.PaymentProcessedEvent;
import com.truthstream.orderviewservice.service.OrderProjectionService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.listener.ConsumerSeekAware.ConsumerSeekCallback;
import org.springframework.kafka.support.Acknowledgment;

@ExtendWith(MockitoExtension.class)
class OrderEventsListenerTest {

	@Mock
	private OrderProjectionService projectionService;
	@Mock
	private Acknowledgment acknowledgment;
	@Mock
	private ConsumerSeekCallback seekCallback;

	private ObjectMapper objectMapper;
	private OrderEventsListener listener;

	@BeforeEach
	void setUp() {
		objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
		listener = new OrderEventsListener(objectMapper, projectionService);
	}

	@Test
	void onOrderCreated_appliesProjectionAndThenAcknowledgesOffset() throws Exception {
		OrderCreatedEvent event = new OrderCreatedEvent(UUID.randomUUID(), "c1", new BigDecimal("10.00"), "CREATED",
				Instant.parse("2026-01-01T00:00:00Z"));
		String json = objectMapper.writeValueAsString(event);

		listener.onOrderCreated(json, acknowledgment);

		InOrder inOrder = inOrder(projectionService, acknowledgment);
		inOrder.verify(projectionService).applyOrderCreated(event);
		inOrder.verify(acknowledgment).acknowledge();
	}

	@Test
	void onPaymentProcessed_appliesProjectionAndThenAcknowledgesOffset() throws Exception {
		PaymentProcessedEvent event = new PaymentProcessedEvent(UUID.randomUUID(), UUID.randomUUID(), "c1",
				new BigDecimal("10.00"), "PAID", Instant.parse("2026-01-01T00:00:01Z"));
		String json = objectMapper.writeValueAsString(event);

		listener.onPaymentProcessed(json, acknowledgment);

		InOrder inOrder = inOrder(projectionService, acknowledgment);
		inOrder.verify(projectionService).applyPaymentProcessed(event);
		inOrder.verify(acknowledgment).acknowledge();
	}

	@Test
	void replayAllPartitionsFromBeginning_seeksAssignedPartitionsToOffsetZero() {
		TopicPartition ordersPartition = new TopicPartition("orders.created", 0);
		listener.registerSeekCallback(seekCallback);
		listener.onPartitionsAssigned(Map.of(ordersPartition, 5L), seekCallback);

		listener.replayAllPartitionsFromBeginning();

		verify(seekCallback).seekToBeginning(List.of(ordersPartition));
	}
}

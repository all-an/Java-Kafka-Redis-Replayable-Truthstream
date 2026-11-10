package com.truthstream.paymentservice.messaging;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.truthstream.paymentservice.event.OrderCreatedEvent;
import com.truthstream.paymentservice.event.PaymentProcessedEvent;
import com.truthstream.paymentservice.service.PaymentProcessor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

@ExtendWith(MockitoExtension.class)
class OrderCreatedListenerTest {

	@Mock
	private PaymentProcessor paymentProcessor;
	@Mock
	private PaymentEventPublisher paymentEventPublisher;
	@Mock
	private Acknowledgment acknowledgment;

	private ObjectMapper objectMapper;
	private OrderCreatedListener listener;

	@BeforeEach
	void setUp() {
		objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
		listener = new OrderCreatedListener(objectMapper, paymentProcessor, paymentEventPublisher);
	}

	@Test
	void onOrderCreated_processesPublishesAndThenAcknowledgesOffset() throws Exception {
		UUID orderId = UUID.randomUUID();
		OrderCreatedEvent order = new OrderCreatedEvent(orderId, "customer-1", new BigDecimal("50.00"), "CREATED",
				Instant.parse("2026-01-01T00:00:00Z"));
		PaymentProcessedEvent processed = new PaymentProcessedEvent(orderId, UUID.randomUUID(), "customer-1",
				new BigDecimal("50.00"), "PAID", Instant.parse("2026-01-01T00:00:01Z"));
		when(paymentProcessor.process(order)).thenReturn(processed);

		String json = objectMapper.writeValueAsString(order);
		listener.onOrderCreated(json, acknowledgment);

		InOrder orderVerifier = inOrder(paymentProcessor, paymentEventPublisher, acknowledgment);
		orderVerifier.verify(paymentProcessor).process(order);
		orderVerifier.verify(paymentEventPublisher).publish(processed);
		orderVerifier.verify(acknowledgment).acknowledge();
	}

	@Test
	void onOrderCreated_doesNotAcknowledgeOffsetWhenPublishFails() throws Exception {
		UUID orderId = UUID.randomUUID();
		OrderCreatedEvent order = new OrderCreatedEvent(orderId, "customer-1", new BigDecimal("50.00"), "CREATED",
				Instant.parse("2026-01-01T00:00:00Z"));
		PaymentProcessedEvent processed = new PaymentProcessedEvent(orderId, UUID.randomUUID(), "customer-1",
				new BigDecimal("50.00"), "PAID", Instant.parse("2026-01-01T00:00:01Z"));
		when(paymentProcessor.process(order)).thenReturn(processed);
		doThrow(new IllegalStateException("publish failed")).when(paymentEventPublisher).publish(any());

		String json = objectMapper.writeValueAsString(order);

		assertThatThrownBy(() -> listener.onOrderCreated(json, acknowledgment))
				.isInstanceOf(IllegalStateException.class);
		verify(acknowledgment, never()).acknowledge();
	}
}

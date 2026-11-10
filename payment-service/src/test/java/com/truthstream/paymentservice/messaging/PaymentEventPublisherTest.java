package com.truthstream.paymentservice.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.truthstream.paymentservice.event.PaymentProcessedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class PaymentEventPublisherTest {

	@Mock
	private KafkaTemplate<String, String> kafkaTemplate;

	private PaymentEventPublisher publisher;

	@BeforeEach
	void setUp() {
		publisher = new PaymentEventPublisher(kafkaTemplate, new ObjectMapper().registerModule(new JavaTimeModule()),
				"payments.processed");
	}

	@Test
	void publish_sendsSerializedEventKeyedByOrderId() {
		UUID orderId = UUID.randomUUID();
		PaymentProcessedEvent event = new PaymentProcessedEvent(orderId, UUID.randomUUID(), "customer-1",
				new BigDecimal("25.00"), "PAID", Instant.now());
		when(kafkaTemplate.send(eq("payments.processed"), eq(orderId.toString()), anyString()))
				.thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

		publisher.publish(event);

		ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
		verify(kafkaTemplate).send(eq("payments.processed"), eq(orderId.toString()), payloadCaptor.capture());
		assertThat(payloadCaptor.getValue()).contains(orderId.toString()).contains("PAID").contains("customer-1");
	}

	@Test
	void publish_throwsWhenBrokerSendFails() {
		UUID orderId = UUID.randomUUID();
		PaymentProcessedEvent event = new PaymentProcessedEvent(orderId, UUID.randomUUID(), "customer-1",
				new BigDecimal("25.00"), "PAID", Instant.now());
		when(kafkaTemplate.send(eq("payments.processed"), eq(orderId.toString()), anyString()))
				.thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker down")));

		assertThatThrownBy(() -> publisher.publish(event)).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining(orderId.toString());
	}
}

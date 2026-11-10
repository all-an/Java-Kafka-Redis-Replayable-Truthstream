package com.truthstream.paymentservice.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.truthstream.paymentservice.event.OrderCreatedEvent;
import com.truthstream.paymentservice.event.PaymentProcessedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentProcessorTest {

	@Test
	void process_createsPaidEventForOrder() {
		PaymentProcessor processor = new PaymentProcessor(0);
		UUID orderId = UUID.randomUUID();
		OrderCreatedEvent order = new OrderCreatedEvent(orderId, "customer-42", new BigDecimal("99.95"), "CREATED",
				Instant.now());

		PaymentProcessedEvent result = processor.process(order);

		assertThat(result.orderId()).isEqualTo(orderId);
		assertThat(result.paymentId()).isNotNull();
		assertThat(result.customerId()).isEqualTo("customer-42");
		assertThat(result.amount()).isEqualByComparingTo("99.95");
		assertThat(result.status()).isEqualTo("PAID");
		assertThat(result.processedAt()).isNotNull();
	}
}

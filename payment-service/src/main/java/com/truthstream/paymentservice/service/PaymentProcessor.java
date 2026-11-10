package com.truthstream.paymentservice.service;

import com.truthstream.paymentservice.event.OrderCreatedEvent;
import com.truthstream.paymentservice.event.PaymentProcessedEvent;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class PaymentProcessor {

	private static final Logger log = LoggerFactory.getLogger(PaymentProcessor.class);
	private static final String PAID_STATUS = "PAID";

	private final long processingDelayMs;

	public PaymentProcessor(@Value("${truthstream.payment.processing-delay-ms:0}") long processingDelayMs) {
		this.processingDelayMs = processingDelayMs;
	}

	public PaymentProcessedEvent process(OrderCreatedEvent order) {
		log.info("orderId={} status=PAYMENT_PENDING customerId={} amount={}", order.orderId(), order.customerId(),
				order.amount());
		simulateGatewayLatency();
		PaymentProcessedEvent event = new PaymentProcessedEvent(order.orderId(), UUID.randomUUID(), order.customerId(),
				order.amount(), PAID_STATUS, Instant.now());
		log.info("orderId={} status=PAID paymentId={}", event.orderId(), event.paymentId());
		return event;
	}

	private void simulateGatewayLatency() {
		if (processingDelayMs <= 0) {
			return;
		}
		try {
			Thread.sleep(processingDelayMs);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while simulating payment gateway latency", e);
		}
	}
}

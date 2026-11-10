package com.truthstream.orderviewservice.domain;

import com.truthstream.orderviewservice.event.OrderCreatedEvent;
import com.truthstream.orderviewservice.event.PaymentProcessedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderView(UUID id, String customerId, BigDecimal amount, String status, Instant updatedAt) {

	public static final String STATUS_PAYMENT_PENDING = "PAYMENT_PENDING";
	public static final String STATUS_PAID = "PAID";

	public static OrderView fromOrderCreated(OrderCreatedEvent event) {
		return new OrderView(event.orderId(), event.customerId(), event.amount(), STATUS_PAYMENT_PENDING,
				event.createdAt());
	}

	public static OrderView fromPaymentProcessed(PaymentProcessedEvent event) {
		return new OrderView(event.orderId(), event.customerId(), event.amount(), STATUS_PAID, event.processedAt());
	}

	/**
	 * Applies an OrderCreatedEvent to an already-existing view without downgrading
	 * a PAID status if payments.processed was replayed ahead of orders.created.
	 */
	public OrderView mergeOrderCreated(OrderCreatedEvent event) {
		if (STATUS_PAID.equals(this.status)) {
			return new OrderView(this.id, event.customerId(), event.amount(), STATUS_PAID, this.updatedAt);
		}
		return fromOrderCreated(event);
	}

	public OrderView markPaid(PaymentProcessedEvent event) {
		String resolvedCustomer = this.customerId != null ? this.customerId : event.customerId();
		BigDecimal resolvedAmount = this.amount != null ? this.amount : event.amount();
		return new OrderView(this.id, resolvedCustomer, resolvedAmount, STATUS_PAID, event.processedAt());
	}
}

package com.truthstream.orderservice.web;

import com.truthstream.orderservice.domain.Order;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderResponse(UUID id, String customerId, BigDecimal amount, String status, Instant createdAt) {

	public static OrderResponse from(Order order) {
		return new OrderResponse(order.getId(), order.getCustomerId(), order.getAmount(), order.getStatus().name(),
				order.getCreatedAt());
	}
}

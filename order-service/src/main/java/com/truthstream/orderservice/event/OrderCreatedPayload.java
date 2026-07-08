package com.truthstream.orderservice.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderCreatedPayload(UUID orderId, String customerId, BigDecimal amount, String status,
		Instant createdAt) {
}

package com.truthstream.orderviewservice.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentProcessedEvent(UUID orderId, UUID paymentId, String customerId, BigDecimal amount, String status,
		Instant processedAt) {
}

package com.truthstream.orderviewservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.truthstream.orderviewservice.domain.OrderView;
import com.truthstream.orderviewservice.event.OrderCreatedEvent;
import com.truthstream.orderviewservice.event.PaymentProcessedEvent;
import com.truthstream.orderviewservice.repository.OrderViewRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderProjectionServiceTest {

	@Mock
	private OrderViewRepository repository;

	private OrderProjectionService projectionService;

	@BeforeEach
	void setUp() {
		projectionService = new OrderProjectionService(repository);
	}

	@Test
	void applyOrderCreated_storesNewViewWithPaymentPendingStatus() {
		UUID orderId = UUID.randomUUID();
		Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
		OrderCreatedEvent event = new OrderCreatedEvent(orderId, "customer-1", new BigDecimal("30.00"), "CREATED",
				createdAt);
		when(repository.findById(orderId)).thenReturn(Optional.empty());

		OrderView result = projectionService.applyOrderCreated(event);

		assertThat(result.id()).isEqualTo(orderId);
		assertThat(result.customerId()).isEqualTo("customer-1");
		assertThat(result.amount()).isEqualByComparingTo("30.00");
		assertThat(result.status()).isEqualTo(OrderView.STATUS_PAYMENT_PENDING);
		assertThat(result.updatedAt()).isEqualTo(createdAt);
		verify(repository).save(result);
	}

	@Test
	void applyPaymentProcessed_transitionsExistingViewToPaid() {
		UUID orderId = UUID.randomUUID();
		Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
		Instant processedAt = Instant.parse("2026-01-01T10:00:02Z");
		OrderView existing = new OrderView(orderId, "customer-1", new BigDecimal("30.00"),
				OrderView.STATUS_PAYMENT_PENDING, createdAt);
		when(repository.findById(orderId)).thenReturn(Optional.of(existing));

		PaymentProcessedEvent payment = new PaymentProcessedEvent(orderId, UUID.randomUUID(), "customer-1",
				new BigDecimal("30.00"), "PAID", processedAt);

		OrderView result = projectionService.applyPaymentProcessed(payment);

		assertThat(result.status()).isEqualTo(OrderView.STATUS_PAID);
		assertThat(result.updatedAt()).isEqualTo(processedAt);
		verify(repository).save(result);
	}

	@Test
	void applyOrderCreated_doesNotDowngradeStatusWhenPaidEventReplayedFirst() {
		UUID orderId = UUID.randomUUID();
		Instant processedAt = Instant.parse("2026-01-01T10:00:02Z");
		OrderView alreadyPaid = new OrderView(orderId, "customer-1", new BigDecimal("30.00"), OrderView.STATUS_PAID,
				processedAt);
		when(repository.findById(orderId)).thenReturn(Optional.of(alreadyPaid));

		OrderCreatedEvent replayedOrderCreated = new OrderCreatedEvent(orderId, "customer-1", new BigDecimal("30.00"),
				"CREATED", Instant.parse("2026-01-01T10:00:00Z"));

		OrderView result = projectionService.applyOrderCreated(replayedOrderCreated);

		assertThat(result.status()).isEqualTo(OrderView.STATUS_PAID);
		assertThat(result.updatedAt()).isEqualTo(processedAt);
		verify(repository).save(result);
	}
}

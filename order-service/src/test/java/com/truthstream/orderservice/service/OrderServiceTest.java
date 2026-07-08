package com.truthstream.orderservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.truthstream.orderservice.domain.Order;
import com.truthstream.orderservice.domain.OrderStatus;
import com.truthstream.orderservice.domain.OutboxEntry;
import com.truthstream.orderservice.repository.OrderRepository;
import com.truthstream.orderservice.repository.OutboxRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

	@Mock
	private OrderRepository orderRepository;
	@Mock
	private OutboxRepository outboxRepository;

	private OrderService orderService;

	@BeforeEach
	void setUp() {
		orderService = new OrderService(orderRepository, outboxRepository,
				new ObjectMapper().registerModule(new JavaTimeModule()), "orders.created");
	}

	@Test
	void saveOrder_persistsOrderWithCreatedStatus() {
		Order saved = orderService.saveOrder("customer-1", new BigDecimal("19.99"));

		ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
		verify(orderRepository).save(orderCaptor.capture());

		Order persisted = orderCaptor.getValue();
		assertThat(persisted.getId()).isEqualTo(saved.getId());
		assertThat(persisted.getCustomerId()).isEqualTo("customer-1");
		assertThat(persisted.getAmount()).isEqualByComparingTo("19.99");
		assertThat(persisted.getStatus()).isEqualTo(OrderStatus.CREATED);
	}

	@Test
	void saveOrder_writesOutboxEntryForTheSameOrder() {
		Order saved = orderService.saveOrder("customer-2", new BigDecimal("5.00"));

		ArgumentCaptor<OutboxEntry> outboxCaptor = ArgumentCaptor.forClass(OutboxEntry.class);
		verify(outboxRepository).save(outboxCaptor.capture());

		OutboxEntry entry = outboxCaptor.getValue();
		assertThat(entry.getAggregateId()).isEqualTo(saved.getId());
		assertThat(entry.getEventType()).isEqualTo("OrderCreated");
		assertThat(entry.getTopic()).isEqualTo("orders.created");
		assertThat(entry.isPublished()).isFalse();
		assertThat(entry.getPayload()).contains("customer-2").contains(saved.getId().toString());
	}
}

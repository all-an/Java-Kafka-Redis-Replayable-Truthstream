package com.truthstream.orderservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truthstream.orderservice.domain.Order;
import com.truthstream.orderservice.domain.OutboxEntry;
import com.truthstream.orderservice.event.OrderCreatedPayload;
import com.truthstream.orderservice.repository.OrderRepository;
import com.truthstream.orderservice.repository.OutboxRepository;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

	private static final Logger log = LoggerFactory.getLogger(OrderService.class);
	private static final String ORDER_CREATED_EVENT_TYPE = "OrderCreated";

	private final OrderRepository orderRepository;
	private final OutboxRepository outboxRepository;
	private final ObjectMapper objectMapper;
	private final String ordersCreatedTopic;

	public OrderService(OrderRepository orderRepository, OutboxRepository outboxRepository, ObjectMapper objectMapper,
			@Value("${truthstream.outbox.topic}") String ordersCreatedTopic) {
		this.orderRepository = orderRepository;
		this.outboxRepository = outboxRepository;
		this.objectMapper = objectMapper;
		this.ordersCreatedTopic = ordersCreatedTopic;
	}

	@Transactional
	public Order saveOrder(String customerId, BigDecimal amount) {
		Order order = Order.createNew(customerId, amount);
		orderRepository.save(order);
		writeOutboxEntry(order);
		log.info("orderId={} status=CREATED saved order and outbox entry", order.getId());
		return order;
	}

	private void writeOutboxEntry(Order order) {
		String payload = serialize(order);
		OutboxEntry entry = OutboxEntry.forEvent(order.getId(), ORDER_CREATED_EVENT_TYPE, ordersCreatedTopic, payload);
		outboxRepository.save(entry);
	}

	private String serialize(Order order) {
		OrderCreatedPayload payload = new OrderCreatedPayload(order.getId(), order.getCustomerId(), order.getAmount(),
				order.getStatus().name(), order.getCreatedAt());
		try {
			return objectMapper.writeValueAsString(payload);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Failed to serialize OrderCreated event for order " + order.getId(), e);
		}
	}
}

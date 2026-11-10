package com.truthstream.orderviewservice.service;

import com.truthstream.orderviewservice.domain.OrderView;
import com.truthstream.orderviewservice.event.OrderCreatedEvent;
import com.truthstream.orderviewservice.event.PaymentProcessedEvent;
import com.truthstream.orderviewservice.repository.OrderViewRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class OrderProjectionService {

	private static final Logger log = LoggerFactory.getLogger(OrderProjectionService.class);

	private final OrderViewRepository repository;

	public OrderProjectionService(OrderViewRepository repository) {
		this.repository = repository;
	}

	public OrderView applyOrderCreated(OrderCreatedEvent event) {
		OrderView updated = repository.findById(event.orderId()).map(existing -> existing.mergeOrderCreated(event))
				.orElseGet(() -> OrderView.fromOrderCreated(event));
		repository.save(updated);
		log.info("orderId={} status={} event=OrderCreated cached in Redis", updated.id(), updated.status());
		return updated;
	}

	public OrderView applyPaymentProcessed(PaymentProcessedEvent event) {
		OrderView updated = repository.findById(event.orderId()).map(existing -> existing.markPaid(event))
				.orElseGet(() -> OrderView.fromPaymentProcessed(event));
		repository.save(updated);
		log.info("orderId={} status={} event=PaymentProcessed cached in Redis", updated.id(), updated.status());
		return updated;
	}
}

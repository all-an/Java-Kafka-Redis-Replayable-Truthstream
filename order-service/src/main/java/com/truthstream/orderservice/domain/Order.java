package com.truthstream.orderservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order {

	@Id
	private UUID id;

	@Column(name = "customer_id", nullable = false)
	private String customerId;

	@Column(nullable = false)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private OrderStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected Order() {
	}

	public Order(UUID id, String customerId, BigDecimal amount, OrderStatus status, Instant createdAt) {
		this.id = id;
		this.customerId = customerId;
		this.amount = amount;
		this.status = status;
		this.createdAt = createdAt;
	}

	public static Order createNew(String customerId, BigDecimal amount) {
		return new Order(UUID.randomUUID(), customerId, amount, OrderStatus.CREATED, Instant.now());
	}

	public UUID getId() {
		return id;
	}

	public String getCustomerId() {
		return customerId;
	}

	public BigDecimal getAmount() {
		return amount;
	}

	public OrderStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}

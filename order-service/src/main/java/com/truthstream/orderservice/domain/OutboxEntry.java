package com.truthstream.orderservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox")
public class OutboxEntry {

	@Id
	private UUID id;

	@Column(name = "aggregate_id", nullable = false)
	private UUID aggregateId;

	@Column(name = "event_type", nullable = false)
	private String eventType;

	@Column(nullable = false)
	private String topic;

	@Column(nullable = false)
	private String payload;

	@Column(nullable = false)
	private boolean published;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "published_at")
	private Instant publishedAt;

	protected OutboxEntry() {
	}

	public OutboxEntry(UUID id, UUID aggregateId, String eventType, String topic, String payload, Instant createdAt) {
		this.id = id;
		this.aggregateId = aggregateId;
		this.eventType = eventType;
		this.topic = topic;
		this.payload = payload;
		this.published = false;
		this.createdAt = createdAt;
	}

	public static OutboxEntry forEvent(UUID aggregateId, String eventType, String topic, String payload) {
		return new OutboxEntry(UUID.randomUUID(), aggregateId, eventType, topic, payload, Instant.now());
	}

	public void markPublished(Instant publishedAt) {
		this.published = true;
		this.publishedAt = publishedAt;
	}

	public UUID getId() {
		return id;
	}

	public UUID getAggregateId() {
		return aggregateId;
	}

	public String getEventType() {
		return eventType;
	}

	public String getTopic() {
		return topic;
	}

	public String getPayload() {
		return payload;
	}

	public boolean isPublished() {
		return published;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getPublishedAt() {
		return publishedAt;
	}
}

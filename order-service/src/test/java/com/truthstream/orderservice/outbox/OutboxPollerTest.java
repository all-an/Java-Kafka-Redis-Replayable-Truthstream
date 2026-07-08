package com.truthstream.orderservice.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.truthstream.orderservice.domain.OutboxEntry;
import com.truthstream.orderservice.repository.OutboxRepository;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class OutboxPollerTest {

	@Mock
	private OutboxRepository outboxRepository;
	@Mock
	private KafkaTemplate<String, String> kafkaTemplate;

	private OutboxPoller poller;

	@BeforeEach
	void setUp() {
		poller = new OutboxPoller(outboxRepository, kafkaTemplate, 50);
	}

	@Test
	void pollAndPublish_publishesUnpublishedEntryAndMarksItPublished() {
		OutboxEntry entry = OutboxEntry.forEvent(java.util.UUID.randomUUID(), "OrderCreated", "orders.created", "{}");
		when(outboxRepository.findByPublishedFalseOrderByCreatedAtAsc(any(Pageable.class))).thenReturn(List.of(entry));
		when(kafkaTemplate.send(entry.getTopic(), entry.getAggregateId().toString(), entry.getPayload()))
				.thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

		poller.pollAndPublish();

		assertThat(entry.isPublished()).isTrue();
		verify(outboxRepository).save(entry);
	}

	@Test
	void pollAndPublish_leavesEntryUnpublishedWhenKafkaSendFails() {
		OutboxEntry entry = OutboxEntry.forEvent(java.util.UUID.randomUUID(), "OrderCreated", "orders.created", "{}");
		when(outboxRepository.findByPublishedFalseOrderByCreatedAtAsc(any(Pageable.class))).thenReturn(List.of(entry));
		when(kafkaTemplate.send(entry.getTopic(), entry.getAggregateId().toString(), entry.getPayload()))
				.thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker unavailable")));

		poller.pollAndPublish();

		assertThat(entry.isPublished()).isFalse();
		verify(outboxRepository, never()).save(any());
	}
}

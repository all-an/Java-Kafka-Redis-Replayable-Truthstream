package com.truthstream.orderservice.outbox;

import com.truthstream.orderservice.domain.OutboxEntry;
import com.truthstream.orderservice.repository.OutboxRepository;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Publishes unpublished outbox rows to Kafka. A row is only marked published
 * after the broker acknowledges the send; a failed send is retried on the next
 * poll rather than lost.
 */
@Component
public class OutboxPoller {

	private static final Logger log = LoggerFactory.getLogger(OutboxPoller.class);
	private static final long SEND_TIMEOUT_SECONDS = 5;

	private final OutboxRepository outboxRepository;
	private final KafkaTemplate<String, String> kafkaTemplate;
	private final int batchSize;

	public OutboxPoller(OutboxRepository outboxRepository, KafkaTemplate<String, String> kafkaTemplate,
			@Value("${truthstream.outbox.batch-size}") int batchSize) {
		this.outboxRepository = outboxRepository;
		this.kafkaTemplate = kafkaTemplate;
		this.batchSize = batchSize;
	}

	@Scheduled(fixedDelayString = "${truthstream.outbox.poll-interval-ms}")
	public void pollAndPublish() {
		List<OutboxEntry> unpublished = outboxRepository
				.findByPublishedFalseOrderByCreatedAtAsc(PageRequest.of(0, batchSize));
		unpublished.forEach(this::publishEvent);
	}

	private void publishEvent(OutboxEntry entry) {
		try {
			kafkaTemplate.send(entry.getTopic(), entry.getAggregateId().toString(), entry.getPayload())
					.get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
			markOutboxPublished(entry);
			log.info("orderId={} status=PUBLISHED topic={} outboxId={}", entry.getAggregateId(), entry.getTopic(),
					entry.getId());
		} catch (Exception e) {
			log.warn("orderId={} status=PUBLISH_FAILED topic={} outboxId={} will retry next poll",
					entry.getAggregateId(), entry.getTopic(), entry.getId(), e);
		}
	}

	private void markOutboxPublished(OutboxEntry entry) {
		entry.markPublished(Instant.now());
		outboxRepository.save(entry);
	}
}

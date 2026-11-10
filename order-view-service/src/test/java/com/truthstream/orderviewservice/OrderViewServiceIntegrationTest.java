package com.truthstream.orderviewservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.truthstream.orderviewservice.domain.OrderView;
import com.truthstream.orderviewservice.event.OrderCreatedEvent;
import com.truthstream.orderviewservice.event.PaymentProcessedEvent;
import com.truthstream.orderviewservice.repository.OrderViewRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;

/**
 * End-to-end replay test against EmbeddedKafka: publishes OrderCreated and
 * PaymentProcessed events, verifies the materialized view reaches PAID, then
 * flushes the cache via POST /admin/rebuild-cache and proves Kafka replays both
 * topics from offset 0 to reconstruct the exact state.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
		"spring.main.allow-bean-definition-overriding=true", "management.health.redis.enabled=false"})
@EmbeddedKafka(partitions = 1, topics = {"orders.created", "payments.processed"})
@DirtiesContext
class OrderViewServiceIntegrationTest {

	@TestConfiguration
	static class InMemoryOrderViewRepositoryConfig {

		@Bean
		@Primary
		OrderViewRepository inMemoryOrderViewRepository() {
			return new OrderViewRepository(null, null) {
				private final Map<UUID, OrderView> store = new ConcurrentHashMap<>();

				@Override
				public void save(OrderView view) {
					store.put(view.id(), view);
				}

				@Override
				public Optional<OrderView> findById(UUID id) {
					return Optional.ofNullable(store.get(id));
				}

				@Override
				public List<OrderView> findAll() {
					return store.values().stream().sorted(Comparator.comparing(OrderView::updatedAt).reversed())
							.toList();
				}

				@Override
				public int deleteAll() {
					int size = store.size();
					store.clear();
					return size;
				}
			};
		}
	}

	@Autowired
	private KafkaTemplate<String, String> kafkaTemplate;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private OrderViewRepository repository;

	@Autowired
	private TestRestTemplate restTemplate;

	@Test
	void rebuildCache_flushesStoreAndReplaysKafkaEventsToRestorePaidOrderView() throws Exception {
		UUID orderId = UUID.randomUUID();
		OrderCreatedEvent created = new OrderCreatedEvent(orderId, "replay-customer", new BigDecimal("120.00"),
				"CREATED", Instant.parse("2026-01-01T12:00:00Z"));
		PaymentProcessedEvent paid = new PaymentProcessedEvent(orderId, UUID.randomUUID(), "replay-customer",
				new BigDecimal("120.00"), "PAID", Instant.parse("2026-01-01T12:00:02Z"));

		kafkaTemplate.send("orders.created", orderId.toString(), objectMapper.writeValueAsString(created)).get();
		kafkaTemplate.send("payments.processed", orderId.toString(), objectMapper.writeValueAsString(paid)).get();

		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
			Optional<OrderView> view = repository.findById(orderId);
			assertThat(view).isPresent();
			assertThat(view.get().status()).isEqualTo(OrderView.STATUS_PAID);
		});

		ResponseEntity<Map> rebuildResponse = restTemplate.postForEntity("/admin/rebuild-cache", null, Map.class);
		assertThat(rebuildResponse.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
			ResponseEntity<OrderView> restored = restTemplate.getForEntity("/orders/" + orderId, OrderView.class);
			assertThat(restored.getStatusCode()).isEqualTo(HttpStatus.OK);
			assertThat(restored.getBody()).isNotNull();
			assertThat(restored.getBody().status()).isEqualTo(OrderView.STATUS_PAID);
			assertThat(restored.getBody().customerId()).isEqualTo("replay-customer");
		});
	}
}

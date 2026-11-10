package com.truthstream.orderviewservice.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.truthstream.orderviewservice.domain.OrderView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class OrderViewRepositoryTest {

	@Mock
	private StringRedisTemplate redisTemplate;
	@Mock
	private ValueOperations<String, String> valueOperations;
	@Mock
	private SetOperations<String, String> setOperations;

	private ObjectMapper objectMapper;
	private OrderViewRepository repository;

	@BeforeEach
	void setUp() {
		objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
		repository = new OrderViewRepository(redisTemplate, objectMapper);
	}

	@Test
	void save_writesOrderJsonAndAddsIdToIndexSet() {
		when(redisTemplate.opsForValue()).thenReturn(valueOperations);
		when(redisTemplate.opsForSet()).thenReturn(setOperations);

		UUID id = UUID.randomUUID();
		OrderView view = new OrderView(id, "customer-1", new BigDecimal("15.00"), OrderView.STATUS_PAID, Instant.now());

		repository.save(view);

		verify(valueOperations).set(eq("order:" + id), anyString());
		verify(setOperations).add("orders:index", id.toString());
	}

	@Test
	void findAll_returnsOrdersSortedByUpdatedAtDescending() throws Exception {
		when(redisTemplate.opsForSet()).thenReturn(setOperations);
		when(redisTemplate.opsForValue()).thenReturn(valueOperations);

		UUID olderId = UUID.randomUUID();
		UUID newerId = UUID.randomUUID();
		OrderView older = new OrderView(olderId, "c1", new BigDecimal("10.00"), "PAID",
				Instant.parse("2026-01-01T10:00:00Z"));
		OrderView newer = new OrderView(newerId, "c2", new BigDecimal("20.00"), "PAID",
				Instant.parse("2026-01-01T10:05:00Z"));

		when(setOperations.members("orders:index")).thenReturn(Set.of(olderId.toString(), newerId.toString()));
		when(valueOperations.multiGet(anyList()))
				.thenReturn(List.of(objectMapper.writeValueAsString(older), objectMapper.writeValueAsString(newer)));

		List<OrderView> results = repository.findAll();

		assertThat(results).extracting(OrderView::id).containsExactly(newerId, olderId);
	}

	@Test
	void deleteAll_deletesIndexedOrdersAndIndexKey() {
		when(redisTemplate.opsForSet()).thenReturn(setOperations);
		UUID id = UUID.randomUUID();
		when(setOperations.members("orders:index")).thenReturn(Set.of(id.toString()));

		int deletedCount = repository.deleteAll();

		assertThat(deletedCount).isEqualTo(1);
		verify(redisTemplate).delete(List.of("order:" + id, "orders:index"));
	}
}

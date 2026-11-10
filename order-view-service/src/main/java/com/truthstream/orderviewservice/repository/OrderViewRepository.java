package com.truthstream.orderviewservice.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truthstream.orderviewservice.domain.OrderView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OrderViewRepository {

	static final String KEY_PREFIX = "order:";
	static final String INDEX_KEY = "orders:index";

	private final StringRedisTemplate redisTemplate;
	private final ObjectMapper objectMapper;

	public OrderViewRepository(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
		this.redisTemplate = redisTemplate;
		this.objectMapper = objectMapper;
	}

	public void save(OrderView view) {
		String key = keyFor(view.id());
		redisTemplate.opsForValue().set(key, serialize(view));
		redisTemplate.opsForSet().add(INDEX_KEY, view.id().toString());
	}

	public Optional<OrderView> findById(UUID id) {
		String json = redisTemplate.opsForValue().get(keyFor(id));
		if (json == null) {
			return Optional.empty();
		}
		return Optional.of(deserialize(json));
	}

	public List<OrderView> findAll() {
		Set<String> ids = redisTemplate.opsForSet().members(INDEX_KEY);
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		List<String> keys = ids.stream().map(id -> KEY_PREFIX + id).toList();
		List<String> payloads = redisTemplate.opsForValue().multiGet(keys);
		if (payloads == null) {
			return List.of();
		}
		return payloads.stream().filter(Objects::nonNull).map(this::deserialize)
				.sorted(Comparator.comparing(OrderView::updatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
				.toList();
	}

	public int deleteAll() {
		Set<String> ids = redisTemplate.opsForSet().members(INDEX_KEY);
		List<String> keysToDelete = new ArrayList<>();
		if (ids != null) {
			ids.forEach(id -> keysToDelete.add(KEY_PREFIX + id));
		}
		int orderKeyCount = keysToDelete.size();
		keysToDelete.add(INDEX_KEY);
		redisTemplate.delete(keysToDelete);
		return orderKeyCount;
	}

	private String keyFor(UUID id) {
		return KEY_PREFIX + id;
	}

	private String serialize(OrderView view) {
		try {
			return objectMapper.writeValueAsString(view);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Failed to serialize OrderView " + view.id(), e);
		}
	}

	private OrderView deserialize(String json) {
		try {
			return objectMapper.readValue(json, OrderView.class);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Failed to deserialize OrderView from Redis", e);
		}
	}
}

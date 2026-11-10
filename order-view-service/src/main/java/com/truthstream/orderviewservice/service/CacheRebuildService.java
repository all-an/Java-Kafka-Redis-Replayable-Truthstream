package com.truthstream.orderviewservice.service;

import com.truthstream.orderviewservice.messaging.OrderEventsListener;
import com.truthstream.orderviewservice.repository.OrderViewRepository;
import com.truthstream.orderviewservice.web.RebuildCacheResponse;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class CacheRebuildService {

	private static final Logger log = LoggerFactory.getLogger(CacheRebuildService.class);

	private final OrderViewRepository repository;
	private final OrderEventsListener orderEventsListener;
	private final List<String> replayedTopics;

	public CacheRebuildService(OrderViewRepository repository, OrderEventsListener orderEventsListener,
			@Value("${truthstream.topics.orders-created}") String ordersCreatedTopic,
			@Value("${truthstream.topics.payments-processed}") String paymentsProcessedTopic) {
		this.repository = repository;
		this.orderEventsListener = orderEventsListener;
		this.replayedTopics = List.of(ordersCreatedTopic, paymentsProcessedTopic);
	}

	public RebuildCacheResponse rebuildCache() {
		int flushed = repository.deleteAll();
		orderEventsListener.replayAllPartitionsFromBeginning();
		log.info("status=CACHE_REBUILD_TRIGGERED keysFlushed={} topics={}", flushed, replayedTopics);
		return new RebuildCacheResponse(flushed, replayedTopics, Instant.now());
	}
}

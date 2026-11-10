package com.truthstream.orderviewservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

import com.truthstream.orderviewservice.messaging.OrderEventsListener;
import com.truthstream.orderviewservice.repository.OrderViewRepository;
import com.truthstream.orderviewservice.web.RebuildCacheResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CacheRebuildServiceTest {

	@Mock
	private OrderViewRepository repository;
	@Mock
	private OrderEventsListener listener;

	private CacheRebuildService rebuildService;

	@BeforeEach
	void setUp() {
		rebuildService = new CacheRebuildService(repository, listener, "orders.created", "payments.processed");
	}

	@Test
	void rebuildCache_flushesRedisBeforeSeekingKafkaOffsetsToBeginning() {
		when(repository.deleteAll()).thenReturn(4);

		RebuildCacheResponse response = rebuildService.rebuildCache();

		InOrder inOrder = inOrder(repository, listener);
		inOrder.verify(repository).deleteAll();
		inOrder.verify(listener).replayAllPartitionsFromBeginning();

		assertThat(response.keysFlushed()).isEqualTo(4);
		assertThat(response.replayedTopics()).containsExactly("orders.created", "payments.processed");
		assertThat(response.triggeredAt()).isNotNull();
	}
}

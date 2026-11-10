package com.truthstream.orderviewservice.web;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.truthstream.orderviewservice.domain.OrderView;
import com.truthstream.orderviewservice.repository.OrderViewRepository;
import com.truthstream.orderviewservice.service.CacheRebuildService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({OrderViewController.class, AdminCacheController.class})
class OrderViewControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private OrderViewRepository repository;

	@MockBean
	private CacheRebuildService cacheRebuildService;

	@Test
	void listOrders_returnsCachedOrders() throws Exception {
		UUID orderId = UUID.randomUUID();
		OrderView view = new OrderView(orderId, "customer-1", new BigDecimal("19.99"), "PAID",
				Instant.parse("2026-01-01T00:00:00Z"));
		when(repository.findAll()).thenReturn(List.of(view));

		mockMvc.perform(get("/orders")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id", is(orderId.toString()))).andExpect(jsonPath("$[0].status", is("PAID")));
	}

	@Test
	void getOrder_returns404WhenNotInRedis() throws Exception {
		UUID orderId = UUID.randomUUID();
		when(repository.findById(orderId)).thenReturn(Optional.empty());

		mockMvc.perform(get("/orders/{id}", orderId)).andExpect(status().isNotFound());
	}

	@Test
	void rebuildCache_returns202WithRebuildSummary() throws Exception {
		RebuildCacheResponse summary = new RebuildCacheResponse(3, List.of("orders.created", "payments.processed"),
				Instant.parse("2026-01-01T00:00:00Z"));
		when(cacheRebuildService.rebuildCache()).thenReturn(summary);

		mockMvc.perform(post("/admin/rebuild-cache")).andExpect(status().isAccepted())
				.andExpect(jsonPath("$.keysFlushed", is(3))).andExpect(jsonPath("$.replayedTopics", hasSize(2)));
	}
}

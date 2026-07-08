package com.truthstream.orderservice.web;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.truthstream.orderservice.domain.Order;
import com.truthstream.orderservice.service.OrderService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private OrderService orderService;

	@Test
	void createOrder_returns201WithPersistedOrder() throws Exception {
		Order order = Order.createNew("customer-1", new BigDecimal("12.50"));
		when(orderService.saveOrder(eq("customer-1"), any(BigDecimal.class))).thenReturn(order);

		mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
				.content("{\"customerId\":\"customer-1\",\"amount\":12.50}")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.id", notNullValue())).andExpect(jsonPath("$.customerId", is("customer-1")))
				.andExpect(jsonPath("$.status", is("CREATED")));
	}

	@Test
	void createOrder_rejectsBlankCustomerId() throws Exception {
		mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
				.content("{\"customerId\":\"\",\"amount\":12.50}")).andExpect(status().isBadRequest());
	}
}

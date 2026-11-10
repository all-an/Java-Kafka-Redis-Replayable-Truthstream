package com.truthstream.orderservice.web;

import com.truthstream.orderservice.domain.Order;
import com.truthstream.orderservice.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orders")
@CrossOrigin(origins = "${truthstream.cors.allowed-origins:http://localhost:4200}")
public class OrderController {

	private final OrderService orderService;

	public OrderController(OrderService orderService) {
		this.orderService = orderService;
	}

	@PostMapping
	public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
		Order order = orderService.saveOrder(request.customerId(), request.amount());
		return ResponseEntity.status(HttpStatus.CREATED).body(OrderResponse.from(order));
	}
}

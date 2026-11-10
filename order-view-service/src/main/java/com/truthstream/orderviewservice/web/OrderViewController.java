package com.truthstream.orderviewservice.web;

import com.truthstream.orderviewservice.domain.OrderView;
import com.truthstream.orderviewservice.repository.OrderViewRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orders")
@CrossOrigin(origins = "${truthstream.cors.allowed-origins:http://localhost:4200}")
public class OrderViewController {

	private final OrderViewRepository repository;

	public OrderViewController(OrderViewRepository repository) {
		this.repository = repository;
	}

	@GetMapping
	public List<OrderView> listOrders() {
		return repository.findAll();
	}

	@GetMapping("/{id}")
	public ResponseEntity<OrderView> getOrder(@PathVariable UUID id) {
		return repository.findById(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
	}
}

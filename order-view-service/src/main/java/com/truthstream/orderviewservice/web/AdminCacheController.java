package com.truthstream.orderviewservice.web;

import com.truthstream.orderviewservice.service.CacheRebuildService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
@CrossOrigin(origins = "${truthstream.cors.allowed-origins:http://localhost:4200}")
public class AdminCacheController {

	private final CacheRebuildService cacheRebuildService;

	public AdminCacheController(CacheRebuildService cacheRebuildService) {
		this.cacheRebuildService = cacheRebuildService;
	}

	@PostMapping("/rebuild-cache")
	public ResponseEntity<RebuildCacheResponse> rebuildCache() {
		return ResponseEntity.accepted().body(cacheRebuildService.rebuildCache());
	}
}

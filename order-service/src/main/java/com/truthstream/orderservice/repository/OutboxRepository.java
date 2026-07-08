package com.truthstream.orderservice.repository;

import com.truthstream.orderservice.domain.OutboxEntry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxRepository extends JpaRepository<OutboxEntry, UUID> {

	List<OutboxEntry> findByPublishedFalseOrderByCreatedAtAsc(Pageable pageable);
}

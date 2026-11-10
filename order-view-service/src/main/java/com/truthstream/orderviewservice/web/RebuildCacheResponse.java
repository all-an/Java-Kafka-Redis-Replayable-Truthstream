package com.truthstream.orderviewservice.web;

import java.time.Instant;
import java.util.List;

public record RebuildCacheResponse(int keysFlushed, List<String> replayedTopics, Instant triggeredAt) {
}

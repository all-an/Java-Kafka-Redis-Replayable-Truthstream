CREATE TABLE orders (
    id          UUID PRIMARY KEY,
    customer_id VARCHAR(64)    NOT NULL,
    amount      NUMERIC(12, 2) NOT NULL,
    status      VARCHAR(32)    NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL
);

CREATE TABLE outbox (
    id           UUID PRIMARY KEY,
    aggregate_id UUID         NOT NULL,
    event_type   VARCHAR(64)  NOT NULL,
    topic        VARCHAR(128) NOT NULL,
    payload      TEXT         NOT NULL,
    published    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ
);

-- Poller scans for unpublished rows in creation order; this keeps that scan an index lookup.
CREATE INDEX idx_outbox_unpublished ON outbox (created_at) WHERE published = FALSE;

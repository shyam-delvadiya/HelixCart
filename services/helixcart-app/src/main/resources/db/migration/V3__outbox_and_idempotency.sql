-- HelixCart — Phase 4 Event-Driven Architecture
-- Adds transactional outbox storage and consumer-side idempotency tracking.
--
-- Backward compatibility:
--   Additive migration introducing two new tables; existing tables are untouched.
-- Rollback plan (manual):
--   DROP TABLE IF EXISTS processed_events;
--   DROP TABLE IF EXISTS outbox_events;

CREATE TABLE outbox_events (
    id              UUID            PRIMARY KEY,
    aggregate_type  VARCHAR(100)    NOT NULL,
    aggregate_id    UUID            NOT NULL,
    event_type      VARCHAR(150)    NOT NULL,
    correlation_id  VARCHAR(100),
    payload         JSONB           NOT NULL,
    status          VARCHAR(20)     NOT NULL DEFAULT 'PENDING'
                    CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    retry_count     INTEGER         NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    next_attempt_at TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    published_at    TIMESTAMPTZ,
    last_error      TEXT
);

CREATE INDEX idx_outbox_events_poll
    ON outbox_events (next_attempt_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_outbox_events_aggregate
    ON outbox_events (aggregate_type, aggregate_id);

CREATE TABLE processed_events (
    event_id        UUID            NOT NULL,
    consumer_group  VARCHAR(100)    NOT NULL,
    event_type      VARCHAR(150)    NOT NULL,
    processed_at    TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    PRIMARY KEY (event_id, consumer_group)
);

CREATE INDEX idx_processed_events_consumer_type
    ON processed_events (consumer_group, event_type);

-- ParikshaHub database bootstrap.
-- This file runs once, automatically, the first time the postgres container
-- starts with an empty data volume (see docker-compose.yml's
-- docker-entrypoint-initdb.d mount).

-- One schema per service. Each service's Spring Boot app only ever connects
-- using credentials/search_path scoped to its own schema, so no service can
-- accidentally query another service's tables directly - the only way data
-- crosses a service boundary is through broker.events below.
CREATE SCHEMA IF NOT EXISTS app;       -- application-service: candidates, payments, objections
CREATE SCHEMA IF NOT EXISTS alloc;     -- allocation-service: seat allocation, admit cards
CREATE SCHEMA IF NOT EXISTS scoring;   -- scoring-results-service: OMR batches, answer keys
CREATE SCHEMA IF NOT EXISTS results;   -- scoring-results-service: published read-model
CREATE SCHEMA IF NOT EXISTS notify;    -- notify: SMS/WhatsApp/webhook delivery log
CREATE SCHEMA IF NOT EXISTS broker;    -- shared: the event outbox/queue table below

-- The shared outbox + work queue. Every service writes rows here (in the same
-- transaction as its own business-data writes) instead of calling another
-- service directly or using a separate message broker. A background poller in
-- each interested service claims rows with SELECT ... FOR UPDATE SKIP LOCKED
-- (see common-lib's EventPoller) so this one table acts as our queue, our
-- retry mechanism, and our dead-letter store.
CREATE TABLE broker.events (
    id              BIGSERIAL PRIMARY KEY,
    topic           VARCHAR(100) NOT NULL,
    payload         JSONB NOT NULL,
    priority        INT NOT NULL DEFAULT 0,          -- higher = processed first (e.g. urgent photo updates)
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'PROCESSING', 'DONE', 'DEAD')),
    attempts        INT NOT NULL DEFAULT 0,
    max_attempts    INT NOT NULL DEFAULT 5,
    available_at    TIMESTAMPTZ NOT NULL DEFAULT now(), -- used for retry backoff: not picked up until this time
    correlation_id  VARCHAR(64),
    source_service  VARCHAR(50) NOT NULL,
    last_error      TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Partial index matching the WHERE/ORDER BY of the poller's claim query, so
-- "find the next PENDING events by priority" stays fast even once this table
-- has millions of DONE rows sitting in it.
CREATE INDEX idx_broker_events_poll
    ON broker.events (priority DESC, created_at ASC)
    WHERE status = 'PENDING';

-- application-service: candidates and their exam-fee payments.
CREATE TABLE app.candidates (
    id                      BIGSERIAL PRIMARY KEY,
    full_name               VARCHAR(200) NOT NULL,
    email                   VARCHAR(200) NOT NULL,
    phone                   VARCHAR(20) NOT NULL,
    district_preference     VARCHAR(100) NOT NULL,
    accessibility_needs     BOOLEAN NOT NULL DEFAULT false,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE app.payments (
    id                  BIGSERIAL PRIMARY KEY,
    candidate_id        BIGINT NOT NULL REFERENCES app.candidates (id),
    -- Client-supplied key (one per payment attempt). The UNIQUE constraint is
    -- what lets PaymentRepository use "INSERT ... ON CONFLICT (idempotency_key)
    -- DO NOTHING" to guarantee a candidate is never charged twice for the
    -- same attempt, even if their request times out and they retry it.
    idempotency_key     VARCHAR(100) NOT NULL UNIQUE,
    amount_paise        INT NOT NULL,
    status              VARCHAR(20) NOT NULL CHECK (status IN ('SUCCESS', 'FAILED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- allocation-service's own record of which candidates are eligible for seat
-- allocation, built up from PAYMENT_CONFIRMED events. No foreign key to
-- app.candidates here on purpose: allocation-service must never depend
-- directly on application-service's tables - everything it needs travels in
-- the event payload instead.
CREATE TABLE alloc.eligible_candidates (
    id                      BIGSERIAL PRIMARY KEY,
    -- UNIQUE makes event processing idempotent: if a PAYMENT_CONFIRMED event
    -- is redelivered (e.g. EventPoller retried after a crash before marking
    -- it DONE), inserting it again for the same candidate is a harmless no-op.
    candidate_id            BIGINT NOT NULL UNIQUE,
    district_preference     VARCHAR(100) NOT NULL,
    requires_accessibility  BOOLEAN NOT NULL DEFAULT false,
    payment_confirmed_at    TIMESTAMPTZ NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE alloc.centres (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    district    VARCHAR(100) NOT NULL
);

CREATE TABLE alloc.seats (
    id              BIGSERIAL PRIMARY KEY,
    centre_id       BIGINT NOT NULL REFERENCES alloc.centres (id),
    seat_number     VARCHAR(20) NOT NULL,
    is_accessible   BOOLEAN NOT NULL DEFAULT false, -- ground-floor / scribe-eligible seat
    UNIQUE (centre_id, seat_number)
);

CREATE TABLE alloc.allocations (
    id              BIGSERIAL PRIMARY KEY,
    -- UNIQUE on candidate_id: a candidate can never be allocated twice, even
    -- if the allocation run is triggered again later.
    candidate_id    BIGINT NOT NULL UNIQUE REFERENCES alloc.eligible_candidates (candidate_id),
    -- UNIQUE on seat_id: this is the actual "zero overbooking" guarantee -
    -- the database itself refuses a second candidate ever being inserted
    -- against the same seat.
    seat_id         BIGINT NOT NULL UNIQUE REFERENCES alloc.seats (id),
    centre_id       BIGINT NOT NULL REFERENCES alloc.centres (id),
    allocated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Sample seed data for local development/demo only - the real 450-centre
-- inventory would be imported separately, not hand-written here.
INSERT INTO alloc.centres (name, district) VALUES
    ('Patna Govt. School Centre 1', 'Patna'),
    ('Patna Govt. School Centre 2', 'Patna'),
    ('Gaya Public School Centre 1', 'Gaya'),
    ('Gaya Public School Centre 2', 'Gaya'),
    ('Bhagalpur Govt. School Centre 1', 'Bhagalpur'),
    ('Bhagalpur Govt. School Centre 2', 'Bhagalpur'),
    ('Muzaffarpur Govt. School Centre 1', 'Muzaffarpur'),
    ('Muzaffarpur Govt. School Centre 2', 'Muzaffarpur');

-- 10 seats per centre: 8 regular, 2 accessible (ground-floor/scribe).
INSERT INTO alloc.seats (centre_id, seat_number, is_accessible)
SELECT c.id, seat_number, is_accessible
FROM alloc.centres c
CROSS JOIN LATERAL (
    VALUES ('A1', false), ('A2', false), ('A3', false), ('A4', false),
           ('A5', false), ('A6', false), ('A7', false), ('A8', false),
           ('A9', true), ('A10', true)
) AS s(seat_number, is_accessible);

CREATE TABLE alloc.admit_cards (
    id              BIGSERIAL PRIMARY KEY,
    candidate_id    BIGINT NOT NULL REFERENCES alloc.eligible_candidates (candidate_id),
    seat_id         BIGINT NOT NULL REFERENCES alloc.seats (id),
    -- version lets a candidate be issued a new admit card later (e.g. after a
    -- centre cancellation) without deleting history; a future slice will add
    -- the "mark the old version INVALID" workflow.
    version         INT NOT NULL DEFAULT 1,
    -- Random token embedded in the admit card's QR code. Scanning it looks up
    -- status by qr_token, not by candidate_id, so a replaced admit card can be
    -- invalidated (status -> 'INVALID') instantly everywhere it was printed,
    -- without needing to reach every scanner device.
    qr_token        VARCHAR(100) NOT NULL UNIQUE,
    storage_key     VARCHAR(300) NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INVALID')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (candidate_id, version)
);

CREATE TABLE scoring.answer_keys (
    id                  BIGSERIAL PRIMARY KEY,
    question_id         VARCHAR(100) NOT NULL,
    version             VARCHAR(10) NOT NULL CHECK (version IN ('v1', 'v2')),
    correct_option      VARCHAR(10),
    is_dropped          BOOLEAN NOT NULL DEFAULT false,
    is_multi_correct    BOOLEAN NOT NULL DEFAULT false,
    accepted_options    VARCHAR(50),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Each version is an immutable, independent snapshot of the whole answer
    -- key - v2 doesn't edit v1's rows, it adds new ones alongside them - so
    -- scoring can be re-run against whichever version is in effect, and the
    -- difference between v1 and v2 rows is itself the audit trail of what
    -- the objection-review process changed (dropped/multi-correct questions).
    UNIQUE (question_id, version)
);

CREATE TABLE scoring.omr_batches (
    id                  BIGSERIAL PRIMARY KEY,
    -- UNIQUE here is the dedupe guard: re-uploading the exact same file
    -- (e.g. a client retrying after a network timeout) is recognized by its
    -- content hash and treated as a no-op instead of being processed twice.
    file_sha256         VARCHAR(64) NOT NULL UNIQUE,
    original_filename   VARCHAR(300) NOT NULL,
    storage_key         VARCHAR(300) NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'UPLOADED'
                            CHECK (status IN ('UPLOADED', 'PROCESSING', 'PROCESSED', 'FAILED')),
    uploaded_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at        TIMESTAMPTZ
);

CREATE TABLE scoring.omr_responses (
    id              BIGSERIAL PRIMARY KEY,
    batch_id        BIGINT NOT NULL REFERENCES scoring.omr_batches (id),
    candidate_id    BIGINT NOT NULL,
    question_id     VARCHAR(100) NOT NULL,
    selected_option VARCHAR(10) NOT NULL,
    -- One recorded response per candidate per question, no matter how many
    -- batches happen to include that candidate (e.g. a corrected rescan) -
    -- whichever is processed first wins; a later duplicate is a no-op.
    UNIQUE (candidate_id, question_id)
);

CREATE TABLE scoring.scores (
    id                  BIGSERIAL PRIMARY KEY,
    candidate_id        BIGINT NOT NULL,
    answer_key_version  VARCHAR(10) NOT NULL,
    total_score         NUMERIC(6, 2) NOT NULL,
    computed_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- A candidate's score under a given answer key version is computed once
    -- and never silently overwritten - this row is the immutable record.
    UNIQUE (candidate_id, answer_key_version)
);

CREATE TABLE scoring.normalisation_log (
    id              BIGSERIAL PRIMARY KEY,
    score_id        BIGINT NOT NULL REFERENCES scoring.scores (id),
    question_id     VARCHAR(100) NOT NULL,
    -- Why this question contributed what it did to the candidate's score -
    -- this is the audit trail: which questions were dropped or had their
    -- accepted answer widened (multi-correct) during normalisation, versus
    -- a plain correct/incorrect/unanswered outcome.
    reason          VARCHAR(20) NOT NULL
                        CHECK (reason IN ('CORRECT', 'INCORRECT', 'UNANSWERED', 'DROPPED', 'MULTI_CORRECT')),
    marks_awarded   NUMERIC(4, 2) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Isolated read-model: results are copied here once (at publication time) and
-- read from here afterwards. A GET on this table never touches scoring.* or
-- depends on the scoring event pipeline being up, so results keep serving
-- even if the rest of scoring-results-service's processing is stopped.
CREATE TABLE results.publication_schedules (
    id                  BIGSERIAL PRIMARY KEY,
    answer_key_version  VARCHAR(10) NOT NULL,
    scheduled_at        TIMESTAMPTZ NOT NULL,
    published           BOOLEAN NOT NULL DEFAULT false
);

CREATE TABLE results.published_scores (
    id                  BIGSERIAL PRIMARY KEY,
    -- UNIQUE: a candidate has exactly one officially published result.
    candidate_id        BIGINT NOT NULL UNIQUE,
    answer_key_version  VARCHAR(10) NOT NULL,
    total_score         NUMERIC(6, 2) NOT NULL,
    published_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE notify.notifications (
    id                  BIGSERIAL PRIMARY KEY,
    candidate_id        BIGINT NOT NULL,
    channel             VARCHAR(20) NOT NULL CHECK (channel IN ('SMS', 'WHATSAPP')),
    message             VARCHAR(500) NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    -- Guards against sending the same notification twice if the caller
    -- retries the POST (e.g. after a network timeout).
    idempotency_key     VARCHAR(100) NOT NULL UNIQUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    sent_at             TIMESTAMPTZ
);

CREATE TABLE notify.webhook_subscriptions (
    id                  BIGSERIAL PRIMARY KEY,
    department_name     VARCHAR(200) NOT NULL,
    url                 VARCHAR(500) NOT NULL,
    -- Shared HMAC secret, used to sign every delivery to this subscription so
    -- the receiving department can verify the webhook really came from us.
    secret              VARCHAR(200) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE notify.webhook_deliveries (
    id                  BIGSERIAL PRIMARY KEY,
    subscription_id     BIGINT NOT NULL REFERENCES notify.webhook_subscriptions (id),
    event_type          VARCHAR(100) NOT NULL,
    payload             JSONB NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'DELIVERED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
    -- No attempts/retry columns here on purpose: WEBHOOK_DELIVERY_REQUESTED
    -- events already get retry, exponential backoff and dead-lettering for
    -- free from broker.events/EventPoller (see common-lib), so this table
    -- only needs to track whether delivery eventually succeeded.
);

CREATE TABLE app.objections (
    id              BIGSERIAL PRIMARY KEY,
    candidate_id    BIGINT NOT NULL REFERENCES app.candidates (id),
    question_id     VARCHAR(100) NOT NULL,
    reason          TEXT NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'UPHELD', 'REJECTED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at     TIMESTAMPTZ
);

CREATE TABLE app.refunds (
    id                  BIGSERIAL PRIMARY KEY,
    candidate_id        BIGINT NOT NULL REFERENCES app.candidates (id),
    -- UNIQUE here is the actual invariant: at most one refund can ever exist
    -- per objection, enforced by the database itself regardless of what
    -- idempotency key a retried request happens to send.
    objection_id        BIGINT NOT NULL UNIQUE REFERENCES app.objections (id),
    idempotency_key     VARCHAR(100) NOT NULL UNIQUE,
    amount_paise        INT NOT NULL,
    status              VARCHAR(20) NOT NULL CHECK (status IN ('SUCCESS', 'FAILED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

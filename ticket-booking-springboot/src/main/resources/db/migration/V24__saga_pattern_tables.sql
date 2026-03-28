-- =====================================================
-- V24: Saga Pattern — Booking Sagas & Saga Steps tables
-- Supports Orchestration-based Saga Pattern for
-- distributed transaction management with compensation.
-- =====================================================

CREATE TABLE booking_sagas (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL,
    event_id        UUID NOT NULL,
    reservation_id  UUID,
    payment_id      UUID,
    status          VARCHAR(40) NOT NULL DEFAULT 'STARTED',
    current_step    VARCHAR(50),
    failure_reason  TEXT,
    compensation_details TEXT,
    created_at      TIMESTAMPTZ DEFAULT now(),
    updated_at      TIMESTAMPTZ DEFAULT now(),
    completed_at    TIMESTAMPTZ,

    CONSTRAINT fk_saga_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT fk_saga_event FOREIGN KEY (event_id) REFERENCES events(id)
);

CREATE TABLE saga_steps (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    saga_id               UUID NOT NULL,
    step_name             VARCHAR(50) NOT NULL,
    step_order            INT NOT NULL,
    status                VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    request               TEXT,
    response              TEXT,
    failure_reason        TEXT,
    compensated           BOOLEAN DEFAULT FALSE,
    compensation_details  TEXT,
    created_at            TIMESTAMPTZ DEFAULT now(),
    completed_at          TIMESTAMPTZ,

    CONSTRAINT fk_step_saga FOREIGN KEY (saga_id) REFERENCES booking_sagas(id) ON DELETE CASCADE
);

-- Indexes for efficient querying
CREATE INDEX idx_saga_user_id ON booking_sagas(user_id);
CREATE INDEX idx_saga_status ON booking_sagas(status);
CREATE INDEX idx_saga_event_id ON booking_sagas(event_id);
CREATE INDEX idx_saga_steps_saga ON saga_steps(saga_id);
CREATE INDEX idx_saga_steps_status ON saga_steps(status);

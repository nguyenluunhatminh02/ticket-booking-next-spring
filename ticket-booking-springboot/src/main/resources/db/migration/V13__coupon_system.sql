-- Coupon system
CREATE TABLE IF NOT EXISTS coupons (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(50)    NOT NULL UNIQUE,
    description     VARCHAR(500),
    discount_type   VARCHAR(20)    NOT NULL,          -- PERCENTAGE | FIXED_AMOUNT
    discount_value  DECIMAL(10,2)  NOT NULL,           -- percentage (0-100) or fixed amount
    currency        VARCHAR(3)     DEFAULT 'USD',      -- for FIXED_AMOUNT type
    max_uses        INTEGER,                           -- NULL = unlimited
    current_uses    INTEGER        NOT NULL DEFAULT 0,
    max_uses_per_user INTEGER      DEFAULT 1,
    min_purchase_amount DECIMAL(10,2),                 -- minimum cart total to apply
    max_discount_amount DECIMAL(10,2),                 -- cap for PERCENTAGE type
    event_id        UUID           REFERENCES events(id) ON DELETE SET NULL, -- NULL = all events
    valid_from      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    valid_until     TIMESTAMPTZ,                       -- NULL = no expiry
    active          BOOLEAN        NOT NULL DEFAULT TRUE,
    created_by      UUID           REFERENCES users(id),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_coupons_code ON coupons(code);
CREATE INDEX idx_coupons_event_id ON coupons(event_id);
CREATE INDEX idx_coupons_active ON coupons(active);

-- Track per-user coupon usage
CREATE TABLE IF NOT EXISTS coupon_usages (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    coupon_id       UUID           NOT NULL REFERENCES coupons(id) ON DELETE CASCADE,
    user_id         UUID           NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    reservation_id  UUID           REFERENCES reservations(id) ON DELETE SET NULL,
    discount_amount DECIMAL(10,2)  NOT NULL,
    used_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_coupon_usages_coupon_user ON coupon_usages(coupon_id, user_id);
CREATE INDEX idx_coupon_usages_reservation ON coupon_usages(reservation_id);

-- Add coupon fields to reservations
ALTER TABLE reservations ADD COLUMN IF NOT EXISTS coupon_id UUID REFERENCES coupons(id) ON DELETE SET NULL;
ALTER TABLE reservations ADD COLUMN IF NOT EXISTS discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0;

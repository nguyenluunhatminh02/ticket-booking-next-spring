-- V20: Resale Marketplace
-- Creates resale_listings table for official ticket resale/transfer system.

CREATE TABLE IF NOT EXISTS resale_listings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES tickets(id),
    event_id UUID NOT NULL REFERENCES events(id),
    seller_id UUID NOT NULL REFERENCES users(id),
    buyer_id UUID REFERENCES users(id),
    new_ticket_id UUID REFERENCES tickets(id),

    asking_price DECIMAL(10,2) NOT NULL,
    original_price DECIMAL(10,2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',

    platform_fee_percent DECIMAL(5,2) DEFAULT 5.00,
    platform_fee_amount DECIMAL(10,2),
    seller_payout DECIMAL(10,2),

    status VARCHAR(20) NOT NULL DEFAULT 'LISTED',

    lock_expires_at TIMESTAMP WITH TIME ZONE,
    sold_at TIMESTAMP WITH TIME ZONE,
    cancelled_at TIMESTAMP WITH TIME ZONE,

    version BIGINT DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

-- Performance indexes
CREATE INDEX IF NOT EXISTS idx_resale_event_status ON resale_listings(event_id, status);
CREATE INDEX IF NOT EXISTS idx_resale_seller ON resale_listings(seller_id);
CREATE INDEX IF NOT EXISTS idx_resale_buyer ON resale_listings(buyer_id);
CREATE INDEX IF NOT EXISTS idx_resale_status ON resale_listings(status);
CREATE INDEX IF NOT EXISTS idx_resale_lock_expires ON resale_listings(lock_expires_at) WHERE status = 'LOCKED';

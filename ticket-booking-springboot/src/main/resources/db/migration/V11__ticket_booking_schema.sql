-- V11: Ticket Booking System Schema
-- Creates venues, events, ticket_tiers, seats, reservations, reservation_items,
-- payments, queue_entries, booking_audit_logs tables

-- Venues
CREATE TABLE venues (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(255) NOT NULL,
    address VARCHAR(500),
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100),
    country VARCHAR(100) NOT NULL DEFAULT 'US',
    zip_code VARCHAR(20),
    capacity INT NOT NULL,
    seat_map_config JSONB,
    image_url VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_venues_city ON venues(city);
CREATE INDEX idx_venues_country ON venues(country);

-- Events
CREATE TABLE events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    venue_id UUID NOT NULL REFERENCES venues(id),
    created_by UUID REFERENCES users(id),
    name VARCHAR(500) NOT NULL,
    description TEXT,
    artist_name VARCHAR(255),
    category VARCHAR(50) NOT NULL DEFAULT 'CONCERT',
    event_date TIMESTAMPTZ NOT NULL,
    doors_open_at TIMESTAMPTZ,
    status VARCHAR(50) NOT NULL DEFAULT 'DRAFT',
    cover_image_url VARCHAR(500),
    total_tickets INT NOT NULL DEFAULT 0,
    available_tickets INT NOT NULL DEFAULT 0,
    on_sale_at TIMESTAMPTZ,
    presale_at TIMESTAMPTZ,
    max_tickets_per_user INT NOT NULL DEFAULT 4,
    queue_enabled BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_events_venue ON events(venue_id);
CREATE INDEX idx_events_status ON events(status);
CREATE INDEX idx_events_category ON events(category);
CREATE INDEX idx_events_event_date ON events(event_date);
CREATE INDEX idx_events_artist ON events(artist_name);
CREATE INDEX idx_events_on_sale_at ON events(on_sale_at);
-- Full-text search index
CREATE INDEX idx_events_search ON events USING gin(
    to_tsvector('english', coalesce(name, '') || ' ' || coalesce(artist_name, '') || ' ' || coalesce(description, ''))
);

-- Ticket Tiers
CREATE TABLE ticket_tiers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id UUID NOT NULL REFERENCES events(id),
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    price DECIMAL(10,2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    total_quantity INT NOT NULL,
    available_quantity INT NOT NULL,
    max_per_user INT NOT NULL DEFAULT 4,
    sort_order INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_ticket_tiers_event ON ticket_tiers(event_id);

-- Seats
CREATE TABLE seats (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    venue_id UUID NOT NULL REFERENCES venues(id),
    event_id UUID REFERENCES events(id),
    tier_id UUID REFERENCES ticket_tiers(id),
    section VARCHAR(50) NOT NULL,
    row_name VARCHAR(10) NOT NULL,
    seat_number INT NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'AVAILABLE',
    price_override DECIMAL(10,2),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_seats_venue ON seats(venue_id);
CREATE INDEX idx_seats_event ON seats(event_id);
CREATE INDEX idx_seats_tier ON seats(tier_id);
CREATE INDEX idx_seats_section ON seats(event_id, section);
CREATE UNIQUE INDEX uk_seats_event_section_row_number ON seats(event_id, section, row_name, seat_number);

-- Reservations
CREATE TABLE reservations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),
    event_id UUID NOT NULL REFERENCES events(id),
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    total_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    ticket_count INT NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ NOT NULL,
    confirmed_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_reservations_user ON reservations(user_id);
CREATE INDEX idx_reservations_event ON reservations(event_id);
CREATE INDEX idx_reservations_status ON reservations(status);
CREATE INDEX idx_reservations_expires ON reservations(expires_at) WHERE status = 'PENDING';

-- Reservation Items
CREATE TABLE reservation_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL REFERENCES reservations(id) ON DELETE CASCADE,
    seat_id UUID REFERENCES seats(id),
    tier_id UUID NOT NULL REFERENCES ticket_tiers(id),
    price_at_booking DECIMAL(10,2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_reservation_items_reservation ON reservation_items(reservation_id);
CREATE INDEX idx_reservation_items_seat ON reservation_items(seat_id);

-- Payments
CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL REFERENCES reservations(id),
    user_id UUID NOT NULL REFERENCES users(id),
    amount DECIMAL(10,2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    provider VARCHAR(50) NOT NULL DEFAULT 'STRIPE',
    provider_payment_id VARCHAR(255),
    provider_client_secret VARCHAR(500),
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    failure_reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_payments_reservation ON payments(reservation_id);
CREATE INDEX idx_payments_user ON payments(user_id);
CREATE INDEX idx_payments_status ON payments(status);
CREATE INDEX idx_payments_provider_id ON payments(provider_payment_id);

-- Queue Entries
CREATE TABLE queue_entries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),
    event_id UUID NOT NULL REFERENCES events(id),
    queue_token VARCHAR(255) NOT NULL UNIQUE,
    position INT NOT NULL DEFAULT 0,
    status VARCHAR(50) NOT NULL DEFAULT 'WAITING',
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    activated_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ
);
CREATE INDEX idx_queue_entries_event_status ON queue_entries(event_id, status);
CREATE INDEX idx_queue_entries_token ON queue_entries(queue_token);
CREATE INDEX idx_queue_entries_position ON queue_entries(event_id, position);
CREATE UNIQUE INDEX uk_queue_entries_user_event ON queue_entries(user_id, event_id);

-- Booking Audit Logs
CREATE TABLE booking_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID REFERENCES users(id),
    event_id UUID REFERENCES events(id),
    action VARCHAR(100) NOT NULL,
    resource_type VARCHAR(50),
    resource_id VARCHAR(255),
    details_json JSONB,
    ip_address VARCHAR(45),
    user_agent TEXT,
    success BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_booking_audit_user ON booking_audit_logs(user_id);
CREATE INDEX idx_booking_audit_event ON booking_audit_logs(event_id);
CREATE INDEX idx_booking_audit_action ON booking_audit_logs(action);
CREATE INDEX idx_booking_audit_created ON booking_audit_logs(created_at);

-- V15: Add comments, tickets, check-ins, event schedules, organizers, and enhanced features

-- ============================================================
-- 1. ORGANIZERS
-- ============================================================
CREATE TABLE organizers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),
    name VARCHAR(255) NOT NULL,
    description TEXT,
    logo_url VARCHAR(1000),
    website VARCHAR(500),
    contact_email VARCHAR(255),
    contact_phone VARCHAR(50),
    follower_count INTEGER NOT NULL DEFAULT 0,
    verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE TABLE organizer_followers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organizer_id UUID NOT NULL REFERENCES organizers(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    followed_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    UNIQUE(organizer_id, user_id)
);

CREATE INDEX idx_organizer_user ON organizers(user_id);
CREATE INDEX idx_organizer_followers_user ON organizer_followers(user_id);
CREATE INDEX idx_organizer_followers_org ON organizer_followers(organizer_id);

-- ============================================================
-- 2. EVENT ENHANCEMENTS
-- ============================================================

-- Event mode: OFFLINE, ONLINE, HYBRID
ALTER TABLE events ADD COLUMN event_mode VARCHAR(20) NOT NULL DEFAULT 'OFFLINE';
ALTER TABLE events ADD COLUMN streaming_url VARCHAR(1000);
ALTER TABLE events ADD COLUMN organizer_id UUID REFERENCES organizers(id);
ALTER TABLE events ADD COLUMN end_date TIMESTAMP WITH TIME ZONE;
ALTER TABLE events ADD COLUMN banner_url VARCHAR(1000);

CREATE INDEX idx_events_organizer ON events(organizer_id);
CREATE INDEX idx_events_mode ON events(event_mode);

-- ============================================================
-- 3. EVENT SCHEDULES (Agenda / Timeline)
-- ============================================================
CREATE TABLE event_schedules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    performer VARCHAR(255),
    day_number INTEGER NOT NULL DEFAULT 1,
    start_time TIMESTAMP WITH TIME ZONE NOT NULL,
    end_time TIMESTAMP WITH TIME ZONE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE INDEX idx_event_schedules_event ON event_schedules(event_id);

-- ============================================================
-- 4. TICKET TIER ENHANCEMENTS (Time-based pricing, Group packages)
-- ============================================================
ALTER TABLE ticket_tiers ADD COLUMN pricing_phase VARCHAR(20) NOT NULL DEFAULT 'REGULAR';
ALTER TABLE ticket_tiers ADD COLUMN early_bird_price DECIMAL(10,2);
ALTER TABLE ticket_tiers ADD COLUMN last_minute_price DECIMAL(10,2);
ALTER TABLE ticket_tiers ADD COLUMN early_bird_end_date TIMESTAMP WITH TIME ZONE;
ALTER TABLE ticket_tiers ADD COLUMN last_minute_start_date TIMESTAMP WITH TIME ZONE;
ALTER TABLE ticket_tiers ADD COLUMN group_min_quantity INTEGER;
ALTER TABLE ticket_tiers ADD COLUMN group_discount_percent DECIMAL(5,2);
ALTER TABLE ticket_tiers ADD COLUMN tier_type VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED';
-- tier_type: ASSIGNED (pick exact seat), ZONE (pick zone, free seating), GA (general admission)
ALTER TABLE ticket_tiers ADD COLUMN zone_name VARCHAR(100);
ALTER TABLE ticket_tiers ADD COLUMN zone_capacity INTEGER;

-- ============================================================
-- 5. TICKETS (Issued tickets with QR codes)
-- ============================================================
CREATE TABLE tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_code VARCHAR(64) NOT NULL UNIQUE,
    reservation_id UUID NOT NULL REFERENCES reservations(id),
    user_id UUID NOT NULL REFERENCES users(id),
    event_id UUID NOT NULL REFERENCES events(id),
    tier_id UUID NOT NULL REFERENCES ticket_tiers(id),
    seat_id UUID REFERENCES seats(id),
    qr_code_data TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'VALID',
    tier_name VARCHAR(100),
    seat_label VARCHAR(100),
    price DECIMAL(10,2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    issued_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    used_at TIMESTAMP WITH TIME ZONE,
    cancelled_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_tickets_user ON tickets(user_id);
CREATE INDEX idx_tickets_event ON tickets(event_id);
CREATE INDEX idx_tickets_reservation ON tickets(reservation_id);
CREATE INDEX idx_tickets_code ON tickets(ticket_code);
CREATE INDEX idx_tickets_status ON tickets(status);

-- ============================================================
-- 6. CHECK-INS
-- ============================================================
CREATE TABLE check_ins (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES tickets(id),
    event_id UUID NOT NULL REFERENCES events(id),
    checked_in_by UUID NOT NULL REFERENCES users(id),
    check_in_latitude DOUBLE PRECISION,
    check_in_longitude DOUBLE PRECISION,
    device_info VARCHAR(500),
    successful BOOLEAN NOT NULL DEFAULT TRUE,
    failure_reason VARCHAR(500),
    checked_in_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE INDEX idx_checkins_ticket ON check_ins(ticket_id);
CREATE INDEX idx_checkins_event ON check_ins(event_id);

-- ============================================================
-- 7. COMMENTS (with badge from ticket tier)
-- ============================================================
CREATE TABLE comments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),
    event_id UUID NOT NULL REFERENCES events(id),
    content TEXT NOT NULL,
    rating INTEGER CHECK (rating >= 1 AND rating <= 5),
    badge_type VARCHAR(50),
    badge_label VARCHAR(100),
    parent_id UUID REFERENCES comments(id) ON DELETE CASCADE,
    edited BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE INDEX idx_comments_event ON comments(event_id);
CREATE INDEX idx_comments_user ON comments(user_id);
CREATE INDEX idx_comments_parent ON comments(parent_id);

-- ============================================================
-- 8. DASHBOARD: Revenue aggregation support
-- ============================================================
CREATE INDEX idx_payments_completed ON payments(status, completed_at) WHERE status = 'COMPLETED';
CREATE INDEX idx_payments_provider ON payments(provider);
CREATE INDEX idx_reservations_confirmed ON reservations(status, confirmed_at) WHERE status = 'CONFIRMED';

-- ============================================================
-- 9. SEED: Create organizer for existing admin (if any)
-- ============================================================
INSERT INTO organizers (id, user_id, name, description, verified)
SELECT '00000000-0000-0000-0000-000000000001', u.id, 'TicketBox Official', 'Official event organizer for TicketBox platform', TRUE
FROM users u
JOIN user_roles ur ON u.id = ur.user_id
JOIN roles r ON ur.role_id = r.id
WHERE r.name = 'ROLE_ADMIN'
LIMIT 1;

-- Link existing events to default organizer
UPDATE events SET organizer_id = '00000000-0000-0000-0000-000000000001'
WHERE organizer_id IS NULL AND EXISTS (SELECT 1 FROM organizers WHERE id = '00000000-0000-0000-0000-000000000001');

-- Seed event schedules for existing events
INSERT INTO event_schedules (event_id, title, performer, day_number, start_time, end_time, sort_order) VALUES
-- Taylor Swift (b0000000...01)
('b0000000-0000-0000-0000-000000000001', 'Doors Open & DJ Warm-up', 'DJ Guest', 1, '2026-06-15 10:00:00+00', '2026-06-15 11:30:00+00', 1),
('b0000000-0000-0000-0000-000000000001', 'Opening Act', 'Sabrina Carpenter', 1, '2026-06-15 11:30:00+00', '2026-06-15 12:30:00+00', 2),
('b0000000-0000-0000-0000-000000000001', 'Main Show - Taylor Swift', 'Taylor Swift', 1, '2026-06-15 12:30:00+00', '2026-06-15 15:00:00+00', 3),
-- Ed Sheeran (b0000000...02)
('b0000000-0000-0000-0000-000000000002', 'Doors Open', NULL, 1, '2026-07-20 17:00:00+00', '2026-07-20 18:00:00+00', 1),
('b0000000-0000-0000-0000-000000000002', 'Special Guest Performance', 'Passenger', 1, '2026-07-20 18:00:00+00', '2026-07-20 19:00:00+00', 2),
('b0000000-0000-0000-0000-000000000002', 'Ed Sheeran Live', 'Ed Sheeran', 1, '2026-07-20 19:00:00+00', '2026-07-20 22:00:00+00', 3),
-- Tech Conference (b0000000...06) - multi-day
('b0000000-0000-0000-0000-000000000006', 'Keynote: Future of AI', 'Dr. Minh Pham', 1, '2026-11-15 01:00:00+00', '2026-11-15 02:00:00+00', 1),
('b0000000-0000-0000-0000-000000000006', 'Workshop: Cloud Architecture', 'AWS Team', 1, '2026-11-15 02:30:00+00', '2026-11-15 04:30:00+00', 2),
('b0000000-0000-0000-0000-000000000006', 'Panel: Open Source', 'Community Leaders', 1, '2026-11-15 05:00:00+00', '2026-11-15 06:00:00+00', 3),
('b0000000-0000-0000-0000-000000000006', 'Networking & Closing', NULL, 1, '2026-11-15 06:00:00+00', '2026-11-15 07:00:00+00', 4);

-- V19: Seed Valentine's Day Concert (Feb 14, 2026) for livestream testing
-- Also add event_media table for media gallery feature

-- ============================================================
-- 1. Event Media table for image/video gallery
-- ============================================================
CREATE TABLE IF NOT EXISTS event_media (
    id UUID DEFAULT uuid_generate_v4() PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    media_type VARCHAR(10) NOT NULL CHECK (media_type IN ('IMAGE', 'VIDEO')),
    file_path VARCHAR(1000) NOT NULL,
    file_name VARCHAR(500) NOT NULL,
    file_size BIGINT,
    content_type VARCHAR(100),
    caption VARCHAR(500),
    sort_order INT DEFAULT 0,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE INDEX idx_event_media_event_id ON event_media(event_id);

-- ============================================================
-- 2. Valentine's Day Concert - Online event for livestream test
-- ============================================================
INSERT INTO events (id, venue_id, name, description, artist_name, category, event_date, doors_open_at,
                    status, total_tickets, available_tickets, max_tickets_per_user, queue_enabled,
                    event_mode, mux_playback_id, end_date, banner_url)
VALUES (
    'b0000000-0000-0000-0000-000000000007',
    'a0000000-0000-0000-0000-000000000001',
    'Valentine''s Day Concert 2026 - Online',
    'Đêm nhạc Valentine đặc biệt 2026! Trải nghiệm trực tuyến với những bản tình ca hay nhất. Xem trực tiếp từ National Stadium, TP.HCM. Chương trình bao gồm biểu diễn live, giao lưu nghệ sĩ, và nhiều hoạt động tương tác.',
    'Various Artists',
    'CONCERT',
    '2026-02-14T12:00:00Z',
    '2026-02-14T11:00:00Z',
    'ON_SALE',
    150, 150, 4, true,
    'ONLINE',
    'EcHgOK9coz5K4rjSwOkoE7Y7O3LN02JqCGRqSFe004Xc',
    '2026-02-14T15:00:00Z',
    NULL
);

-- Ticket Tiers for Valentine Concert
INSERT INTO ticket_tiers (id, event_id, name, description, price, currency, total_quantity, available_quantity, max_per_user, sort_order) VALUES
('c0000000-0000-0000-0000-000000000013', 'b0000000-0000-0000-0000-000000000007', 'VIP', 'VIP access - front row virtual + meet & greet session', 199.99, 'USD', 30, 30, 2, 1),
('c0000000-0000-0000-0000-000000000014', 'b0000000-0000-0000-0000-000000000007', 'Premium', 'Premium access - HD streaming + exclusive content', 99.99, 'USD', 50, 50, 4, 2),
('c0000000-0000-0000-0000-000000000015', 'b0000000-0000-0000-0000-000000000007', 'General', 'General admission - standard streaming', 49.99, 'USD', 70, 70, 4, 3);

-- Generate seats for Valentine Concert (150 seats)
-- VIP: Section VIP, Rows A-C, 10 seats each (30)
INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000007', 'c0000000-0000-0000-0000-000000000013',
       'VIP', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 3) r, generate_series(1, 10) s;

-- Premium: Section PREM, Rows A-E, 10 seats each (50)
INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000007', 'c0000000-0000-0000-0000-000000000014',
       'PREM', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 5) r, generate_series(1, 10) s;

-- General: Section GEN, Rows A-G, 10 seats each (70)
INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000007', 'c0000000-0000-0000-0000-000000000015',
       'GEN', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 7) r, generate_series(1, 10) s;

-- ============================================================
-- 3. Create a ticket for the admin user so they can test livestream
-- ============================================================
-- First, find admin user and create a reservation + ticket
DO $$
DECLARE
    admin_id UUID;
    res_id UUID;
    ticket_id UUID;
    seat_id UUID;
BEGIN
    -- Find admin user
    SELECT u.id INTO admin_id FROM users u
    JOIN user_roles ur ON u.id = ur.user_id
    JOIN roles r ON ur.role_id = r.id
    WHERE r.name IN ('ROLE_ADMIN', 'ADMIN')
    LIMIT 1;

    IF admin_id IS NULL THEN
        RAISE NOTICE 'No admin user found, skipping ticket creation';
        RETURN;
    END IF;

    -- Create reservation
    res_id := uuid_generate_v4();
    INSERT INTO reservations (id, user_id, event_id, status, total_amount, currency, ticket_count, expires_at)
    VALUES (res_id, admin_id, 'b0000000-0000-0000-0000-000000000007', 'COMPLETED', 199.99, 'USD', 1, NOW() + INTERVAL '30 minutes');

    -- Pick a VIP seat
    SELECT id INTO seat_id FROM seats
    WHERE event_id = 'b0000000-0000-0000-0000-000000000007' AND section = 'VIP' AND row_name = 'A' AND seat_number = 1;

    -- Mark the seat as SOLD
    UPDATE seats SET status = 'SOLD' WHERE id = seat_id;

    -- Create reservation item
    INSERT INTO reservation_items (id, reservation_id, seat_id, tier_id, price_at_booking)
    VALUES (uuid_generate_v4(), res_id, seat_id, 'c0000000-0000-0000-0000-000000000013', 199.99);

    -- Create payment
    INSERT INTO payments (id, reservation_id, user_id, amount, currency, status, provider, provider_payment_id)
    VALUES (uuid_generate_v4(), res_id, admin_id, 199.99, 'USD', 'COMPLETED', 'STRIPE', 'seed_valentine_' || uuid_generate_v4());

    -- Create ticket
    ticket_id := uuid_generate_v4();
    INSERT INTO tickets (id, ticket_code, reservation_id, user_id, event_id, tier_id, seat_id, qr_code_data, status, tier_name, seat_label, price, currency)
    VALUES (ticket_id, 'VAL-2026-VIP-001', res_id, admin_id, 'b0000000-0000-0000-0000-000000000007',
            'c0000000-0000-0000-0000-000000000013', seat_id, 'QR-VAL-' || ticket_id, 'VALID',
            'VIP', 'VIP-A-1', 199.99, 'USD');

    -- Update available tickets count
    UPDATE events SET available_tickets = available_tickets - 1 WHERE id = 'b0000000-0000-0000-0000-000000000007';
    UPDATE ticket_tiers SET available_quantity = available_quantity - 1 WHERE id = 'c0000000-0000-0000-0000-000000000013';

    RAISE NOTICE 'Created Valentine Concert ticket for admin user %', admin_id;
END $$;

-- V12: Seed data for ticket booking system
-- Sample venues, events, ticket tiers, and seats

-- Venues
INSERT INTO venues (id, name, address, city, state, country, capacity, image_url) VALUES
('a0000000-0000-0000-0000-000000000001', 'National Stadium', '1 Stadium Drive', 'Ho Chi Minh', NULL, 'VN', 50000, NULL),
('a0000000-0000-0000-0000-000000000002', 'Madison Square Garden', '4 Pennsylvania Plaza', 'New York', 'NY', 'US', 20789, NULL),
('a0000000-0000-0000-0000-000000000003', 'O2 Arena', 'Peninsula Square', 'London', NULL, 'UK', 20000, NULL),
('a0000000-0000-0000-0000-000000000004', 'Tokyo Dome', '1-3-61 Koraku', 'Tokyo', NULL, 'JP', 55000, NULL),
('a0000000-0000-0000-0000-000000000005', 'Sydney Opera House', 'Bennelong Point', 'Sydney', 'NSW', 'AU', 5738, NULL);

-- Events
INSERT INTO events (id, venue_id, name, description, artist_name, category, event_date, doors_open_at, status, total_tickets, available_tickets, max_tickets_per_user, queue_enabled) VALUES
('b0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', 'Taylor Swift - Eras Tour', 'The Eras Tour 2026 - Ho Chi Minh', 'Taylor Swift', 'CONCERT', '2026-06-15 19:00:00+07', '2026-06-15 17:00:00+07', 'ON_SALE', 200, 200, 4, true),
('b0000000-0000-0000-0000-000000000002', 'a0000000-0000-0000-0000-000000000002', 'Ed Sheeran - Mathematics Tour', 'Ed Sheeran live at MSG', 'Ed Sheeran', 'CONCERT', '2026-07-20 20:00:00-04', '2026-07-20 18:00:00-04', 'ON_SALE', 200, 200, 4, false),
('b0000000-0000-0000-0000-000000000003', 'a0000000-0000-0000-0000-000000000003', 'Coldplay - Music of the Spheres', 'Coldplay world tour finale', 'Coldplay', 'CONCERT', '2026-08-10 20:30:00+01', '2026-08-10 18:30:00+01', 'PUBLISHED', 200, 200, 4, false),
('b0000000-0000-0000-0000-000000000004', 'a0000000-0000-0000-0000-000000000004', 'NBA Japan Games 2026', 'Lakers vs Warriors in Tokyo', NULL, 'SPORTS', '2026-10-05 19:00:00+09', '2026-10-05 16:00:00+09', 'DRAFT', 200, 200, 6, false),
('b0000000-0000-0000-0000-000000000005', 'a0000000-0000-0000-0000-000000000005', 'Hamilton - Musical', 'The award-winning musical at Sydney Opera House', NULL, 'THEATER', '2026-09-01 19:30:00+10', '2026-09-01 18:30:00+10', 'ON_SALE', 200, 200, 2, false),
('b0000000-0000-0000-0000-000000000006', 'a0000000-0000-0000-0000-000000000001', 'Tech Conference 2026', 'Annual tech conference in HCMC', NULL, 'CONFERENCE', '2026-11-15 09:00:00+07', '2026-11-15 08:00:00+07', 'ON_SALE', 100, 100, 1, false);

-- Ticket Tiers
INSERT INTO ticket_tiers (id, event_id, name, description, price, currency, total_quantity, available_quantity, max_per_user, sort_order) VALUES
-- Taylor Swift
('c0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001', 'VIP', 'Front row with meet & greet', 499.99, 'USD', 50, 50, 2, 1),
('c0000000-0000-0000-0000-000000000002', 'b0000000-0000-0000-0000-000000000001', 'Premium', 'Sections A-C with great views', 299.99, 'USD', 80, 80, 4, 2),
('c0000000-0000-0000-0000-000000000003', 'b0000000-0000-0000-0000-000000000001', 'General', 'General admission standing', 149.99, 'USD', 70, 70, 4, 3),
-- Ed Sheeran
('c0000000-0000-0000-0000-000000000004', 'b0000000-0000-0000-0000-000000000002', 'VIP', 'Exclusive VIP experience', 399.99, 'USD', 50, 50, 2, 1),
('c0000000-0000-0000-0000-000000000005', 'b0000000-0000-0000-0000-000000000002', 'Standard', 'Standard seating', 149.99, 'USD', 100, 100, 4, 2),
('c0000000-0000-0000-0000-000000000006', 'b0000000-0000-0000-0000-000000000002', 'Economy', 'Upper level seating', 79.99, 'USD', 50, 50, 6, 3),
-- Coldplay
('c0000000-0000-0000-0000-000000000007', 'b0000000-0000-0000-0000-000000000003', 'Golden Circle', 'Closest to stage', 350.00, 'USD', 100, 100, 2, 1),
('c0000000-0000-0000-0000-000000000008', 'b0000000-0000-0000-0000-000000000003', 'General', 'General admission', 120.00, 'USD', 100, 100, 4, 2),
-- Hamilton
('c0000000-0000-0000-0000-000000000009', 'b0000000-0000-0000-0000-000000000005', 'Orchestra', 'Front orchestra seating', 250.00, 'USD', 100, 100, 2, 1),
('c0000000-0000-0000-0000-000000000010', 'b0000000-0000-0000-0000-000000000005', 'Balcony', 'Upper balcony', 120.00, 'USD', 100, 100, 2, 2),
-- Tech Conference
('c0000000-0000-0000-0000-000000000011', 'b0000000-0000-0000-0000-000000000006', 'Full Pass', 'All sessions + networking', 199.00, 'USD', 50, 50, 1, 1),
('c0000000-0000-0000-0000-000000000012', 'b0000000-0000-0000-0000-000000000006', 'Day Pass', 'Single day access', 99.00, 'USD', 50, 50, 1, 2);

-- Generate seats for Taylor Swift event (200 seats)
-- VIP: Section VIP, Rows A-E, 10 seats each (50)
INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000001',
       'VIP', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 5) r, generate_series(1, 10) s;

-- Premium: Section PREM, Rows A-H, 10 seats each (80)
INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000002',
       'PREM', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 8) r, generate_series(1, 10) s;

-- General: Section GEN, Rows A-G, 10 seats each (70)
INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000003',
       'GEN', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 7) r, generate_series(1, 10) s;

-- Generate seats for Ed Sheeran event (200 seats)
INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000002', 'b0000000-0000-0000-0000-000000000002', 'c0000000-0000-0000-0000-000000000004',
       'VIP', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 5) r, generate_series(1, 10) s;

INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000002', 'b0000000-0000-0000-0000-000000000002', 'c0000000-0000-0000-0000-000000000005',
       'STD', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 10) r, generate_series(1, 10) s;

INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000002', 'b0000000-0000-0000-0000-000000000002', 'c0000000-0000-0000-0000-000000000006',
       'ECO', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 5) r, generate_series(1, 10) s;

-- Generate seats for Hamilton event (200 seats)
INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000005', 'b0000000-0000-0000-0000-000000000005', 'c0000000-0000-0000-0000-000000000009',
       'ORCH', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 10) r, generate_series(1, 10) s;

INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
SELECT 'a0000000-0000-0000-0000-000000000005', 'b0000000-0000-0000-0000-000000000005', 'c0000000-0000-0000-0000-000000000010',
       'BALC', chr(64 + r), s, 'AVAILABLE'
FROM generate_series(1, 10) r, generate_series(1, 10) s;

-- V22: Seed 150 diverse events (past COMPLETED, current ON_SALE, upcoming PUBLISHED/ON_SALE)
-- Also adds 10 additional venues worldwide

-- ============================================================
-- 1. Additional Venues (10 more)
-- ============================================================
INSERT INTO venues (id, name, address, city, state, country, capacity, image_url) VALUES
('a0000000-0000-0000-0000-000000000006', 'Wembley Stadium', 'London HA9 0WS', 'London', NULL, 'UK', 90000, NULL),
('a0000000-0000-0000-0000-000000000007', 'Stade de France', '93216 Saint-Denis', 'Paris', NULL, 'FR', 81338, NULL),
('a0000000-0000-0000-0000-000000000008', 'Allianz Arena', 'Werner-Heisenberg-Allee 25', 'Munich', 'BY', 'DE', 75024, NULL),
('a0000000-0000-0000-0000-000000000009', 'Camp Nou', 'C. d''Aristides Maillol', 'Barcelona', NULL, 'ES', 99354, NULL),
('a0000000-0000-0000-0000-000000000010', 'Maracana Stadium', 'Av. Pres. Castelo Branco', 'Rio de Janeiro', 'RJ', 'BR', 78838, NULL),
('a0000000-0000-0000-0000-000000000011', 'Singapore Indoor Stadium', '2 Stadium Walk', 'Singapore', NULL, 'SG', 12000, NULL),
('a0000000-0000-0000-0000-000000000012', 'Seoul Olympic Stadium', '424 Olympic-ro', 'Seoul', NULL, 'KR', 69950, NULL),
('a0000000-0000-0000-0000-000000000013', 'Palais Garnier', 'Place de l''Opera', 'Paris', NULL, 'FR', 1979, NULL),
('a0000000-0000-0000-0000-000000000014', 'Red Rocks Amphitheatre', '18300 W Alameda Pkwy', 'Morrison', 'CO', 'US', 9525, NULL),
('a0000000-0000-0000-0000-000000000015', 'Royal Albert Hall', 'Kensington Gore', 'London', NULL, 'UK', 5272, NULL)
ON CONFLICT (id) DO NOTHING;

-- ============================================================
-- 2. PAST EVENTS (50 events - status COMPLETED)
-- ============================================================
INSERT INTO events (id, venue_id, name, description, artist_name, category, event_date, doors_open_at, status, total_tickets, available_tickets, max_tickets_per_user, queue_enabled, end_date) VALUES
-- Past CONCERTS (20)
('d0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000002', 'Adele - Weekends with Adele', 'The final Las Vegas residency shows', 'Adele', 'CONCERT', '2024-11-23 20:00:00+00', '2024-11-23 18:00:00+00', 'COMPLETED', 200, 0, 4, false, '2024-11-23 23:00:00+00'),
('d0000000-0000-0000-0000-000000000002', 'a0000000-0000-0000-0000-000000000003', 'BTS - Yet to Come', 'BTS reunion concert in London', 'BTS', 'CONCERT', '2024-12-15 19:30:00+00', '2024-12-15 17:30:00+00', 'COMPLETED', 200, 0, 4, true, '2024-12-15 22:30:00+00'),
('d0000000-0000-0000-0000-000000000003', 'a0000000-0000-0000-0000-000000000001', 'Blackpink World Tour - Vietnam', 'Blackpink performs in Ho Chi Minh City', 'Blackpink', 'CONCERT', '2024-10-20 20:00:00+07', '2024-10-20 18:00:00+07', 'COMPLETED', 200, 5, 4, true, '2024-10-20 23:00:00+07'),
('d0000000-0000-0000-0000-000000000004', 'a0000000-0000-0000-0000-000000000004', 'ONE OK ROCK - Luxury Disease Tour', 'ONE OK ROCK at Tokyo Dome', 'ONE OK ROCK', 'CONCERT', '2024-09-14 18:00:00+09', '2024-09-14 16:00:00+09', 'COMPLETED', 200, 10, 4, false, '2024-09-14 21:00:00+09'),
('d0000000-0000-0000-0000-000000000005', 'a0000000-0000-0000-0000-000000000006', 'Harry Styles - Love on Tour', 'Final European show at Wembley', 'Harry Styles', 'CONCERT', '2024-08-10 19:00:00+01', '2024-08-10 17:00:00+01', 'COMPLETED', 200, 0, 4, true, '2024-08-10 22:30:00+01'),
('d0000000-0000-0000-0000-000000000006', 'a0000000-0000-0000-0000-000000000011', 'Bruno Mars - 24K Magic Live', 'Bruno Mars live in Singapore', 'Bruno Mars', 'CONCERT', '2024-07-28 20:00:00+08', '2024-07-28 18:00:00+08', 'COMPLETED', 200, 0, 4, false, '2024-07-28 23:00:00+08'),
('d0000000-0000-0000-0000-000000000007', 'a0000000-0000-0000-0000-000000000012', 'IU - The Golden Hour', 'IU concert in Seoul Olympic Stadium', 'IU', 'CONCERT', '2024-06-15 19:00:00+09', '2024-06-15 17:00:00+09', 'COMPLETED', 200, 0, 6, true, '2024-06-15 22:00:00+09'),
('d0000000-0000-0000-0000-000000000008', 'a0000000-0000-0000-0000-000000000002', 'The Weeknd - After Hours Tour', 'The Weeknd at MSG NYC', 'The Weeknd', 'CONCERT', '2024-05-22 20:30:00-04', '2024-05-22 18:30:00-04', 'COMPLETED', 200, 3, 4, false, '2024-05-22 23:30:00-04'),
('d0000000-0000-0000-0000-000000000009', 'a0000000-0000-0000-0000-000000000014', 'Imagine Dragons - Mercury Tour', 'Live at Red Rocks under the stars', 'Imagine Dragons', 'CONCERT', '2024-04-18 19:00:00-06', '2024-04-18 17:00:00-06', 'COMPLETED', 200, 0, 4, false, '2024-04-18 22:00:00-06'),
('d0000000-0000-0000-0000-000000000010', 'a0000000-0000-0000-0000-000000000015', 'Billie Eilish - Happier Than Ever', 'Intimate show at Royal Albert Hall', 'Billie Eilish', 'CONCERT', '2024-03-08 20:00:00+00', '2024-03-08 18:30:00+00', 'COMPLETED', 150, 0, 2, true, '2024-03-08 22:30:00+00'),
('d0000000-0000-0000-0000-000000000011', 'a0000000-0000-0000-0000-000000000007', 'Dua Lipa - Future Nostalgia Tour', 'Dua Lipa sells out Stade de France', 'Dua Lipa', 'CONCERT', '2024-02-14 20:00:00+01', '2024-02-14 18:00:00+01', 'COMPLETED', 200, 0, 4, true, '2024-02-14 23:00:00+01'),
('d0000000-0000-0000-0000-000000000012', 'a0000000-0000-0000-0000-000000000001', 'Son Tung M-TP - Sky Tour', 'Son Tung M-TP live at National Stadium', 'Son Tung M-TP', 'CONCERT', '2025-01-18 20:00:00+07', '2025-01-18 18:00:00+07', 'COMPLETED', 200, 12, 4, true, '2025-01-18 23:00:00+07'),
('d0000000-0000-0000-0000-000000000013', 'a0000000-0000-0000-0000-000000000005', 'Andrea Bocelli - Opera Night', 'Andrea Bocelli at Sydney Opera House', 'Andrea Bocelli', 'CONCERT', '2025-02-10 19:30:00+11', '2025-02-10 18:00:00+11', 'COMPLETED', 150, 0, 2, false, '2025-02-10 22:00:00+11'),
('d0000000-0000-0000-0000-000000000014', 'a0000000-0000-0000-0000-000000000008', 'Rammstein - Europe Stadium Tour', 'Rammstein pyrotechnics at Allianz Arena', 'Rammstein', 'CONCERT', '2025-03-22 20:00:00+01', '2025-03-22 17:00:00+01', 'COMPLETED', 200, 0, 4, false, '2025-03-22 23:30:00+01'),
('d0000000-0000-0000-0000-000000000015', 'a0000000-0000-0000-0000-000000000002', 'Beyonce - Renaissance World Tour', 'Beyonce live at Madison Square Garden', 'Beyonce', 'CONCERT', '2025-04-05 20:00:00-04', '2025-04-05 18:00:00-04', 'COMPLETED', 200, 0, 4, true, '2025-04-05 23:30:00-04'),
('d0000000-0000-0000-0000-000000000016', 'a0000000-0000-0000-0000-000000000003', 'Kendrick Lamar - Big Steppers Tour', 'Kendrick Lamar at O2 Arena', 'Kendrick Lamar', 'CONCERT', '2025-04-20 20:30:00+01', '2025-04-20 18:30:00+01', 'COMPLETED', 200, 8, 4, false, '2025-04-20 23:00:00+01'),
('d0000000-0000-0000-0000-000000000017', 'a0000000-0000-0000-0000-000000000012', 'SEVENTEEN - Follow Tour', 'SEVENTEEN at Seoul Olympic Stadium', 'SEVENTEEN', 'CONCERT', '2025-05-10 18:00:00+09', '2025-05-10 16:00:00+09', 'COMPLETED', 200, 0, 6, true, '2025-05-10 21:30:00+09'),
('d0000000-0000-0000-0000-000000000018', 'a0000000-0000-0000-0000-000000000011', 'Jay Chou - Carnival World Tour', 'Jay Chou in Singapore Indoor Stadium', 'Jay Chou', 'CONCERT', '2025-05-25 19:30:00+08', '2025-05-25 17:30:00+08', 'COMPLETED', 200, 0, 4, true, '2025-05-25 22:30:00+08'),
('d0000000-0000-0000-0000-000000000019', 'a0000000-0000-0000-0000-000000000006', 'Muse - Will of the People Tour', 'Muse at Wembley Stadium', 'Muse', 'CONCERT', '2025-06-01 19:00:00+01', '2025-06-01 16:00:00+01', 'COMPLETED', 200, 0, 4, false, '2025-06-01 22:30:00+01'),
('d0000000-0000-0000-0000-000000000020', 'a0000000-0000-0000-0000-000000000014', 'Radiohead - A Moon Shaped Pool Live', 'Radiohead returns to Red Rocks', 'Radiohead', 'CONCERT', '2025-06-14 19:30:00-06', '2025-06-14 17:00:00-06', 'COMPLETED', 150, 0, 2, true, '2025-06-14 22:30:00-06'),

-- Past SPORTS (10)
('d0000000-0000-0000-0000-000000000021', 'a0000000-0000-0000-0000-000000000002', 'NBA Finals 2024 - Game 7', 'Celtics vs Mavericks decisive game', NULL, 'SPORTS', '2024-06-17 20:00:00-04', '2024-06-17 17:00:00-04', 'COMPLETED', 200, 0, 4, true, '2024-06-17 23:00:00-04'),
('d0000000-0000-0000-0000-000000000022', 'a0000000-0000-0000-0000-000000000006', 'FA Cup Final 2024', 'Manchester United vs Manchester City', NULL, 'SPORTS', '2024-05-25 15:00:00+01', '2024-05-25 12:00:00+01', 'COMPLETED', 200, 0, 6, true, '2024-05-25 17:30:00+01'),
('d0000000-0000-0000-0000-000000000023', 'a0000000-0000-0000-0000-000000000009', 'El Clasico - La Liga', 'Barcelona vs Real Madrid at Camp Nou', NULL, 'SPORTS', '2024-10-26 21:00:00+02', '2024-10-26 18:00:00+02', 'COMPLETED', 200, 0, 4, true, '2024-10-26 23:00:00+02'),
('d0000000-0000-0000-0000-000000000024', 'a0000000-0000-0000-0000-000000000010', 'Copa Libertadores Final 2024', 'South American champions clash', NULL, 'SPORTS', '2024-11-30 17:00:00-03', '2024-11-30 14:00:00-03', 'COMPLETED', 200, 0, 4, false, '2024-11-30 19:30:00-03'),
('d0000000-0000-0000-0000-000000000025', 'a0000000-0000-0000-0000-000000000004', 'Sumo Grand Tournament - January', 'New Year sumo basho at Tokyo', NULL, 'SPORTS', '2025-01-12 09:00:00+09', '2025-01-12 08:00:00+09', 'COMPLETED', 150, 0, 2, false, '2025-01-12 18:00:00+09'),
('d0000000-0000-0000-0000-000000000026', 'a0000000-0000-0000-0000-000000000008', 'UEFA Champions League Final 2025', 'Champions League final in Munich', NULL, 'SPORTS', '2025-05-31 21:00:00+02', '2025-05-31 18:00:00+02', 'COMPLETED', 200, 0, 4, true, '2025-05-31 23:30:00+02'),
('d0000000-0000-0000-0000-000000000027', 'a0000000-0000-0000-0000-000000000007', 'Roland Garros Final 2025', 'French Open tennis final', NULL, 'SPORTS', '2025-06-08 15:00:00+02', '2025-06-08 12:00:00+02', 'COMPLETED', 150, 0, 2, false, '2025-06-08 18:00:00+02'),
('d0000000-0000-0000-0000-000000000028', 'a0000000-0000-0000-0000-000000000003', 'Wimbledon Finals 2025', 'Wimbledon men''s singles final', NULL, 'SPORTS', '2025-07-13 14:00:00+01', '2025-07-13 11:00:00+01', 'COMPLETED', 150, 0, 2, false, '2025-07-13 18:00:00+01'),
('d0000000-0000-0000-0000-000000000029', 'a0000000-0000-0000-0000-000000000012', 'K-League All-Star Game 2025', 'Korean football all-star spectacular', NULL, 'SPORTS', '2025-07-20 19:00:00+09', '2025-07-20 17:00:00+09', 'COMPLETED', 200, 10, 6, false, '2025-07-20 21:30:00+09'),
('d0000000-0000-0000-0000-000000000030', 'a0000000-0000-0000-0000-000000000011', 'Formula 1 Singapore GP 2025', 'Night race in Marina Bay circuit', NULL, 'SPORTS', '2025-09-21 20:00:00+08', '2025-09-21 16:00:00+08', 'COMPLETED', 200, 0, 4, true, '2025-09-21 23:00:00+08'),

-- Past THEATER (5)
('d0000000-0000-0000-0000-000000000031', 'a0000000-0000-0000-0000-000000000013', 'Phantom of the Opera - Farewell', 'Final performance at Palais Garnier', NULL, 'THEATER', '2024-12-31 19:00:00+01', '2024-12-31 18:00:00+01', 'COMPLETED', 150, 0, 2, false, '2024-12-31 22:00:00+01'),
('d0000000-0000-0000-0000-000000000032', 'a0000000-0000-0000-0000-000000000005', 'Wicked - Australia Premiere', 'Wicked debuts in Sydney', NULL, 'THEATER', '2025-02-28 19:30:00+11', '2025-02-28 18:30:00+11', 'COMPLETED', 150, 5, 2, false, '2025-02-28 22:00:00+11'),
('d0000000-0000-0000-0000-000000000033', 'a0000000-0000-0000-0000-000000000015', 'Les Miserables - Anniversary', '40th anniversary production', NULL, 'THEATER', '2025-03-15 19:00:00+00', '2025-03-15 18:00:00+00', 'COMPLETED', 150, 0, 2, false, '2025-03-15 22:30:00+00'),
('d0000000-0000-0000-0000-000000000034', 'a0000000-0000-0000-0000-000000000002', 'Dear Evan Hansen - Broadway Finale', 'Final Broadway run', NULL, 'THEATER', '2025-04-12 14:00:00-04', '2025-04-12 13:00:00-04', 'COMPLETED', 100, 0, 2, false, '2025-04-12 16:30:00-04'),
('d0000000-0000-0000-0000-000000000035', 'a0000000-0000-0000-0000-000000000004', 'Spirited Away - Stage Musical', 'Studio Ghibli''s Spirited Away on stage', NULL, 'THEATER', '2025-05-20 14:00:00+09', '2025-05-20 13:00:00+09', 'COMPLETED', 150, 0, 2, false, '2025-05-20 16:30:00+09'),

-- Past COMEDY (5)
('d0000000-0000-0000-0000-000000000036', 'a0000000-0000-0000-0000-000000000002', 'Dave Chappelle - Live in NYC', 'Dave Chappelle stand-up special', 'Dave Chappelle', 'COMEDY', '2024-11-09 21:00:00-05', '2024-11-09 19:30:00-05', 'COMPLETED', 150, 0, 2, false, '2024-11-09 23:00:00-05'),
('d0000000-0000-0000-0000-000000000037', 'a0000000-0000-0000-0000-000000000003', 'Jimmy Carr - Terribly Funny', 'Jimmy Carr UK tour finale at O2', 'Jimmy Carr', 'COMEDY', '2025-01-25 20:00:00+00', '2025-01-25 19:00:00+00', 'COMPLETED', 200, 5, 4, false, '2025-01-25 22:00:00+00'),
('d0000000-0000-0000-0000-000000000038', 'a0000000-0000-0000-0000-000000000005', 'Hannah Gadsby - Body of Work', 'Hannah Gadsby live in Sydney', 'Hannah Gadsby', 'COMEDY', '2025-03-02 20:00:00+11', '2025-03-02 19:00:00+11', 'COMPLETED', 100, 0, 2, false, '2025-03-02 22:00:00+11'),
('d0000000-0000-0000-0000-000000000039', 'a0000000-0000-0000-0000-000000000011', 'Nigel Ng - Uncle Roger Live', 'Uncle Roger stand-up in Singapore', 'Nigel Ng', 'COMEDY', '2025-04-15 20:00:00+08', '2025-04-15 19:00:00+08', 'COMPLETED', 150, 0, 4, false, '2025-04-15 22:00:00+08'),
('d0000000-0000-0000-0000-000000000040', 'a0000000-0000-0000-0000-000000000001', 'Tran Thanh Comedy Night', 'Tran Thanh stand-up in HCMC', 'Tran Thanh', 'COMEDY', '2025-05-08 20:30:00+07', '2025-05-08 19:30:00+07', 'COMPLETED', 200, 0, 4, false, '2025-05-08 22:30:00+07'),

-- Past FESTIVALS (5)
('d0000000-0000-0000-0000-000000000041', 'a0000000-0000-0000-0000-000000000006', 'Glastonbury Festival 2024', '3-day music festival at Glastonbury', NULL, 'FESTIVAL', '2024-06-26 12:00:00+01', '2024-06-26 10:00:00+01', 'COMPLETED', 200, 0, 4, false, '2024-06-28 23:00:00+01'),
('d0000000-0000-0000-0000-000000000042', 'a0000000-0000-0000-0000-000000000014', 'Coachella 2025', 'Coachella Valley Music Festival', NULL, 'FESTIVAL', '2025-04-11 12:00:00-07', '2025-04-11 10:00:00-07', 'COMPLETED', 200, 0, 6, true, '2025-04-13 23:00:00-07'),
('d0000000-0000-0000-0000-000000000043', 'a0000000-0000-0000-0000-000000000004', 'Fuji Rock Festival 2025', 'Japan''s biggest outdoor music festival', NULL, 'FESTIVAL', '2025-07-25 11:00:00+09', '2025-07-25 09:00:00+09', 'COMPLETED', 200, 0, 4, false, '2025-07-27 22:00:00+09'),
('d0000000-0000-0000-0000-000000000044', 'a0000000-0000-0000-0000-000000000012', 'Ultra Korea 2025', 'Electronic dance music festival', NULL, 'FESTIVAL', '2025-06-07 14:00:00+09', '2025-06-07 12:00:00+09', 'COMPLETED', 200, 0, 4, true, '2025-06-08 23:00:00+09'),
('d0000000-0000-0000-0000-000000000045', 'a0000000-0000-0000-0000-000000000010', 'Rock in Rio 2025', 'Legendary festival in Rio de Janeiro', NULL, 'FESTIVAL', '2025-09-05 16:00:00-03', '2025-09-05 14:00:00-03', 'COMPLETED', 200, 0, 6, true, '2025-09-07 04:00:00-03'),

-- Past CONFERENCES (5)
('d0000000-0000-0000-0000-000000000046', 'a0000000-0000-0000-0000-000000000011', 'AWS re:Invent Asia 2024', 'Cloud computing conference', NULL, 'CONFERENCE', '2024-11-15 09:00:00+08', '2024-11-15 08:00:00+08', 'COMPLETED', 100, 0, 1, false, '2024-11-17 18:00:00+08'),
('d0000000-0000-0000-0000-000000000047', 'a0000000-0000-0000-0000-000000000001', 'Vietnam Tech Summit 2025', 'Technology and startup conference', NULL, 'CONFERENCE', '2025-03-10 09:00:00+07', '2025-03-10 08:00:00+07', 'COMPLETED', 100, 0, 1, false, '2025-03-11 17:00:00+07'),
('d0000000-0000-0000-0000-000000000048', 'a0000000-0000-0000-0000-000000000007', 'VivaTech Paris 2025', 'Europe''s biggest tech conference', NULL, 'CONFERENCE', '2025-06-11 09:00:00+02', '2025-06-11 08:00:00+02', 'COMPLETED', 200, 10, 2, false, '2025-06-13 18:00:00+02'),
('d0000000-0000-0000-0000-000000000049', 'a0000000-0000-0000-0000-000000000004', 'Tokyo Game Show 2025', 'Annual video game expo', NULL, 'CONFERENCE', '2025-09-25 10:00:00+09', '2025-09-25 09:00:00+09', 'COMPLETED', 200, 0, 2, false, '2025-09-28 18:00:00+09'),
('d0000000-0000-0000-0000-000000000050', 'a0000000-0000-0000-0000-000000000012', 'DevFest Seoul 2025', 'Google Developer Festival in Seoul', NULL, 'CONFERENCE', '2025-10-18 09:00:00+09', '2025-10-18 08:30:00+09', 'COMPLETED', 100, 5, 1, false, '2025-10-18 18:00:00+09')
ON CONFLICT (id) DO NOTHING;

-- ============================================================
-- 3. CURRENT/ONGOING EVENTS (20 events - status ON_SALE/SOLD_OUT)
-- ============================================================
INSERT INTO events (id, venue_id, name, description, artist_name, category, event_date, doors_open_at, status, total_tickets, available_tickets, max_tickets_per_user, queue_enabled, end_date) VALUES
-- Current CONCERTS
('d0000000-0000-0000-0000-000000000051', 'a0000000-0000-0000-0000-000000000003', 'Sabrina Carpenter - Short n Sweet Tour', 'Sabrina Carpenter European leg at O2', 'Sabrina Carpenter', 'CONCERT', '2025-12-20 20:00:00+00', '2025-12-20 18:00:00+00', 'ON_SALE', 200, 45, 4, true, '2025-12-20 23:00:00+00'),
('d0000000-0000-0000-0000-000000000052', 'a0000000-0000-0000-0000-000000000002', 'Post Malone - F-1 Trillion Tour', 'Post Malone country-rap fusion at MSG', 'Post Malone', 'CONCERT', '2025-12-28 20:00:00-05', '2025-12-28 18:00:00-05', 'ON_SALE', 200, 80, 4, false, '2025-12-28 23:00:00-05'),
('d0000000-0000-0000-0000-000000000053', 'a0000000-0000-0000-0000-000000000001', 'My Tam - Lam Gi Mua Troi Mua', 'My Tam live concert HCMC', 'My Tam', 'CONCERT', '2026-01-10 20:00:00+07', '2026-01-10 18:00:00+07', 'ON_SALE', 200, 120, 4, true, '2026-01-10 23:00:00+07'),
('d0000000-0000-0000-0000-000000000054', 'a0000000-0000-0000-0000-000000000011', 'Twice - Ready to Be World Tour', 'Twice in Singapore', 'Twice', 'CONCERT', '2026-01-15 19:00:00+08', '2026-01-15 17:00:00+08', 'SOLD_OUT', 200, 0, 4, true, '2026-01-15 22:00:00+08'),
('d0000000-0000-0000-0000-000000000055', 'a0000000-0000-0000-0000-000000000012', 'Stray Kids - DominATE Tour', 'Stray Kids at Seoul Olympic Stadium', 'Stray Kids', 'CONCERT', '2026-01-25 18:00:00+09', '2026-01-25 16:00:00+09', 'ON_SALE', 200, 30, 6, true, '2026-01-25 21:30:00+09'),
('d0000000-0000-0000-0000-000000000056', 'a0000000-0000-0000-0000-000000000008', 'Coldplay - Music of the Spheres II', 'Coldplay returns to Munich', 'Coldplay', 'CONCERT', '2026-02-08 20:00:00+01', '2026-02-08 17:00:00+01', 'ON_SALE', 200, 60, 4, true, '2026-02-08 23:30:00+01'),
-- Current SPORTS
('d0000000-0000-0000-0000-000000000057', 'a0000000-0000-0000-0000-000000000009', 'La Liga - Barcelona vs Atletico', 'Spanish football clash at Camp Nou', NULL, 'SPORTS', '2026-01-12 21:00:00+01', '2026-01-12 18:00:00+01', 'ON_SALE', 200, 55, 4, true, '2026-01-12 23:00:00+01'),
('d0000000-0000-0000-0000-000000000058', 'a0000000-0000-0000-0000-000000000006', 'Six Nations - England vs France', 'Rugby Six Nations at Wembley', NULL, 'SPORTS', '2026-02-07 16:45:00+00', '2026-02-07 13:00:00+00', 'ON_SALE', 200, 90, 6, true, '2026-02-07 19:00:00+00'),
('d0000000-0000-0000-0000-000000000059', 'a0000000-0000-0000-0000-000000000002', 'UFC 310 - McGregor Return', 'UFC championship fight at MSG', NULL, 'SPORTS', '2026-01-30 22:00:00-05', '2026-01-30 18:00:00-05', 'SOLD_OUT', 200, 0, 4, true, '2026-01-31 02:00:00-05'),
('d0000000-0000-0000-0000-000000000060', 'a0000000-0000-0000-0000-000000000004', 'Japan Open Tennis 2026', 'Tennis tournament in Tokyo', NULL, 'SPORTS', '2026-01-20 10:00:00+09', '2026-01-20 09:00:00+09', 'ON_SALE', 150, 40, 2, false, '2026-01-26 18:00:00+09'),
-- Current THEATER
('d0000000-0000-0000-0000-000000000061', 'a0000000-0000-0000-0000-000000000013', 'Swan Lake - Paris Opera Ballet', 'Tchaikovsky''s masterpiece at Palais Garnier', NULL, 'THEATER', '2026-01-18 19:30:00+01', '2026-01-18 18:30:00+01', 'ON_SALE', 150, 25, 2, false, '2026-01-18 22:00:00+01'),
('d0000000-0000-0000-0000-000000000062', 'a0000000-0000-0000-0000-000000000015', 'The Mousetrap - 75th Anniversary', 'Agatha Christie''s longest-running play', NULL, 'THEATER', '2026-01-22 19:30:00+00', '2026-01-22 18:30:00+00', 'ON_SALE', 100, 15, 2, false, '2026-01-22 22:00:00+00'),
-- Current COMEDY
('d0000000-0000-0000-0000-000000000063', 'a0000000-0000-0000-0000-000000000002', 'John Mulaney - All In', 'John Mulaney stand-up special', 'John Mulaney', 'COMEDY', '2026-01-18 21:00:00-05', '2026-01-18 19:30:00-05', 'ON_SALE', 150, 20, 2, false, '2026-01-18 23:00:00-05'),
('d0000000-0000-0000-0000-000000000064', 'a0000000-0000-0000-0000-000000000003', 'Michael McIntyre - Macnificent', 'Michael McIntyre UK tour at O2', 'Michael McIntyre', 'COMEDY', '2026-02-01 20:00:00+00', '2026-02-01 19:00:00+00', 'ON_SALE', 200, 75, 4, false, '2026-02-01 22:00:00+00'),
-- Current FESTIVALS
('d0000000-0000-0000-0000-000000000065', 'a0000000-0000-0000-0000-000000000001', 'Vietnam Music Festival 2026', 'Multi-genre music festival in HCMC', NULL, 'FESTIVAL', '2026-02-20 12:00:00+07', '2026-02-20 10:00:00+07', 'ON_SALE', 200, 100, 6, true, '2026-02-22 23:00:00+07'),
('d0000000-0000-0000-0000-000000000066', 'a0000000-0000-0000-0000-000000000010', 'Carnival Rio 2026', 'The famous Rio Carnival experience', NULL, 'FESTIVAL', '2026-02-13 18:00:00-03', '2026-02-13 16:00:00-03', 'SOLD_OUT', 200, 0, 4, true, '2026-02-17 06:00:00-03'),
-- Current CONFERENCES
('d0000000-0000-0000-0000-000000000067', 'a0000000-0000-0000-0000-000000000001', 'AI Summit Vietnam 2026', 'Artificial Intelligence and ML conference', NULL, 'CONFERENCE', '2026-02-25 09:00:00+07', '2026-02-25 08:00:00+07', 'ON_SALE', 100, 55, 1, false, '2026-02-26 17:00:00+07'),
('d0000000-0000-0000-0000-000000000068', 'a0000000-0000-0000-0000-000000000004', 'AnimeJapan 2026', 'Japan''s largest anime event', NULL, 'CONFERENCE', '2026-03-28 10:00:00+09', '2026-03-28 09:00:00+09', 'ON_SALE', 200, 85, 2, false, '2026-03-29 18:00:00+09'),
('d0000000-0000-0000-0000-000000000069', 'a0000000-0000-0000-0000-000000000011', 'GDC Asia 2026', 'Game Developers Conference Asia', NULL, 'CONFERENCE', '2026-03-15 09:00:00+08', '2026-03-15 08:30:00+08', 'ON_SALE', 100, 40, 1, false, '2026-03-17 17:00:00+08'),
('d0000000-0000-0000-0000-000000000070', 'a0000000-0000-0000-0000-000000000007', 'Paris Blockchain Week 2026', 'Web3 and blockchain conference', NULL, 'CONFERENCE', '2026-04-08 09:00:00+02', '2026-04-08 08:00:00+02', 'ON_SALE', 150, 70, 2, false, '2026-04-10 18:00:00+02')
ON CONFLICT (id) DO NOTHING;

-- ============================================================
-- 4. UPCOMING/FUTURE EVENTS (80 events - status ON_SALE/PUBLISHED/PRESALE)
-- ============================================================
INSERT INTO events (id, venue_id, name, description, artist_name, category, event_date, doors_open_at, status, total_tickets, available_tickets, max_tickets_per_user, queue_enabled, end_date) VALUES
-- Future CONCERTS (30)
('d0000000-0000-0000-0000-000000000071', 'a0000000-0000-0000-0000-000000000006', 'Taylor Swift - Eras Tour II', 'Taylor Swift returns to Wembley for a new era', 'Taylor Swift', 'CONCERT', '2026-06-20 19:00:00+01', '2026-06-20 16:00:00+01', 'PRESALE', 200, 200, 4, true, '2026-06-20 23:00:00+01'),
('d0000000-0000-0000-0000-000000000072', 'a0000000-0000-0000-0000-000000000002', 'Drake - For All The Dogs Tour', 'Drake live at Madison Square Garden', 'Drake', 'CONCERT', '2026-07-04 21:00:00-04', '2026-07-04 19:00:00-04', 'ON_SALE', 200, 150, 4, true, '2026-07-05 00:00:00-04'),
('d0000000-0000-0000-0000-000000000073', 'a0000000-0000-0000-0000-000000000003', 'Arctic Monkeys - The Car Tour', 'Arctic Monkeys at O2 Arena London', 'Arctic Monkeys', 'CONCERT', '2026-07-15 20:00:00+01', '2026-07-15 18:00:00+01', 'ON_SALE', 200, 180, 4, false, '2026-07-15 23:00:00+01'),
('d0000000-0000-0000-0000-000000000074', 'a0000000-0000-0000-0000-000000000004', 'YOASOBI - Asia Tour', 'YOASOBI live at Tokyo Dome', 'YOASOBI', 'CONCERT', '2026-07-25 18:00:00+09', '2026-07-25 16:00:00+09', 'PRESALE', 200, 200, 4, true, '2026-07-25 21:00:00+09'),
('d0000000-0000-0000-0000-000000000075', 'a0000000-0000-0000-0000-000000000001', 'Dong Nhi - Liveshow 2026', 'Dong Nhi liveshow at National Stadium HCMC', 'Dong Nhi', 'CONCERT', '2026-08-08 20:00:00+07', '2026-08-08 18:00:00+07', 'PUBLISHED', 200, 200, 4, true, '2026-08-08 23:00:00+07'),
('d0000000-0000-0000-0000-000000000076', 'a0000000-0000-0000-0000-000000000008', 'Rammstein - Stadium Tour 2026', 'Rammstein returns to Allianz Arena', 'Rammstein', 'CONCERT', '2026-08-15 20:00:00+02', '2026-08-15 17:00:00+02', 'ON_SALE', 200, 140, 4, false, '2026-08-15 23:30:00+02'),
('d0000000-0000-0000-0000-000000000077', 'a0000000-0000-0000-0000-000000000011', 'NewJeans - Get Up Tour', 'NewJeans concert in Singapore', 'NewJeans', 'CONCERT', '2026-08-22 19:00:00+08', '2026-08-22 17:00:00+08', 'PRESALE', 200, 200, 4, true, '2026-08-22 22:00:00+08'),
('d0000000-0000-0000-0000-000000000078', 'a0000000-0000-0000-0000-000000000012', 'aespa - Armageddon Tour', 'aespa at Seoul Olympic Stadium', 'aespa', 'CONCERT', '2026-09-05 18:00:00+09', '2026-09-05 16:00:00+09', 'ON_SALE', 200, 160, 6, true, '2026-09-05 21:00:00+09'),
('d0000000-0000-0000-0000-000000000079', 'a0000000-0000-0000-0000-000000000014', 'Tame Impala - Red Rocks Special', 'Tame Impala immersive show at Red Rocks', 'Tame Impala', 'CONCERT', '2026-09-12 19:30:00-06', '2026-09-12 17:00:00-06', 'ON_SALE', 150, 150, 2, false, '2026-09-12 22:30:00-06'),
('d0000000-0000-0000-0000-000000000080', 'a0000000-0000-0000-0000-000000000015', 'Adele - Royal Albert Hall Residency', 'Adele intimate performances', 'Adele', 'CONCERT', '2026-09-20 20:00:00+01', '2026-09-20 18:30:00+01', 'PRESALE', 150, 150, 2, true, '2026-09-20 22:30:00+01'),
('d0000000-0000-0000-0000-000000000081', 'a0000000-0000-0000-0000-000000000007', 'Stromae - Multitude Tour', 'Stromae live at Stade de France', 'Stromae', 'CONCERT', '2026-10-03 20:00:00+02', '2026-10-03 17:00:00+02', 'PUBLISHED', 200, 200, 4, true, '2026-10-03 23:00:00+02'),
('d0000000-0000-0000-0000-000000000082', 'a0000000-0000-0000-0000-000000000010', 'Anitta - Funk Generation Tour', 'Anitta at Maracana Rio', 'Anitta', 'CONCERT', '2026-10-10 21:00:00-03', '2026-10-10 19:00:00-03', 'ON_SALE', 200, 170, 4, true, '2026-10-11 00:00:00-03'),
('d0000000-0000-0000-0000-000000000083', 'a0000000-0000-0000-0000-000000000009', 'Rosalia - Motomami Tour', 'Rosalia at Camp Nou Barcelona', 'Rosalia', 'CONCERT', '2026-10-18 20:30:00+02', '2026-10-18 18:00:00+02', 'PUBLISHED', 200, 200, 4, true, '2026-10-18 23:30:00+02'),
('d0000000-0000-0000-0000-000000000084', 'a0000000-0000-0000-0000-000000000001', 'Ha Anh Tuan - See Sing Share Liveshow', 'Ha Anh Tuan acoustic liveshow in HCMC', 'Ha Anh Tuan', 'CONCERT', '2026-11-01 20:00:00+07', '2026-11-01 18:30:00+07', 'ON_SALE', 150, 150, 2, false, '2026-11-01 22:30:00+07'),
('d0000000-0000-0000-0000-000000000085', 'a0000000-0000-0000-0000-000000000002', 'SZA - SOS Tour', 'SZA at Madison Square Garden', 'SZA', 'CONCERT', '2026-11-08 20:30:00-05', '2026-11-08 18:30:00-05', 'ON_SALE', 200, 190, 4, true, '2026-11-08 23:30:00-05'),
('d0000000-0000-0000-0000-000000000086', 'a0000000-0000-0000-0000-000000000003', 'Doja Cat - Scarlet Tour', 'Doja Cat at O2 Arena', 'Doja Cat', 'CONCERT', '2026-11-15 20:00:00+00', '2026-11-15 18:00:00+00', 'ON_SALE', 200, 200, 4, false, '2026-11-15 23:00:00+00'),
('d0000000-0000-0000-0000-000000000087', 'a0000000-0000-0000-0000-000000000004', 'King Gnu - World Tour', 'King Gnu at Tokyo Dome', 'King Gnu', 'CONCERT', '2026-11-22 18:30:00+09', '2026-11-22 16:30:00+09', 'PRESALE', 200, 200, 4, true, '2026-11-22 21:30:00+09'),
('d0000000-0000-0000-0000-000000000088', 'a0000000-0000-0000-0000-000000000008', 'The 1975 - Being Funny Tour', 'The 1975 live in Munich', 'The 1975', 'CONCERT', '2026-12-01 20:00:00+01', '2026-12-01 18:00:00+01', 'PUBLISHED', 200, 200, 4, false, '2026-12-01 23:00:00+01'),
('d0000000-0000-0000-0000-000000000089', 'a0000000-0000-0000-0000-000000000011', 'Jackson Wang - Magic Man Tour', 'Jackson Wang in Singapore', 'Jackson Wang', 'CONCERT', '2026-12-10 19:30:00+08', '2026-12-10 17:30:00+08', 'ON_SALE', 200, 180, 4, true, '2026-12-10 22:30:00+08'),
('d0000000-0000-0000-0000-000000000090', 'a0000000-0000-0000-0000-000000000012', 'LE SSERAFIM - UNFORGIVEN Tour', 'LE SSERAFIM in Seoul', 'LE SSERAFIM', 'CONCERT', '2026-12-20 18:00:00+09', '2026-12-20 16:00:00+09', 'ON_SALE', 200, 160, 6, true, '2026-12-20 21:30:00+09'),
('d0000000-0000-0000-0000-000000000091', 'a0000000-0000-0000-0000-000000000001', 'Den Vau - Liveshow 2027', '100% Rap Viet liveshow in National Stadium', 'Den Vau', 'CONCERT', '2027-01-15 20:00:00+07', '2027-01-15 18:00:00+07', 'PUBLISHED', 200, 200, 4, true, '2027-01-15 23:00:00+07'),
('d0000000-0000-0000-0000-000000000092', 'a0000000-0000-0000-0000-000000000015', 'Laufey - Bewitched Tour', 'Laufey at Royal Albert Hall', 'Laufey', 'CONCERT', '2027-02-14 20:00:00+00', '2027-02-14 18:30:00+00', 'ON_SALE', 150, 150, 2, true, '2027-02-14 22:30:00+00'),
('d0000000-0000-0000-0000-000000000093', 'a0000000-0000-0000-0000-000000000002', 'Tyler the Creator - Chromakopia Tour', 'Tyler at MSG NYC', 'Tyler the Creator', 'CONCERT', '2027-03-01 21:00:00-05', '2027-03-01 19:00:00-05', 'PUBLISHED', 200, 200, 4, false, '2027-03-01 23:30:00-05'),
('d0000000-0000-0000-0000-000000000094', 'a0000000-0000-0000-0000-000000000006', 'Olivia Rodrigo - Guts Tour II', 'Olivia Rodrigo at Wembley', 'Olivia Rodrigo', 'CONCERT', '2027-03-15 19:30:00+00', '2027-03-15 17:30:00+00', 'PRESALE', 200, 200, 4, true, '2027-03-15 22:30:00+00'),
('d0000000-0000-0000-0000-000000000095', 'a0000000-0000-0000-0000-000000000007', 'Daft Punk - Reunion Tour', 'The legendary Daft Punk reunion at Stade de France', 'Daft Punk', 'CONCERT', '2027-04-01 20:30:00+02', '2027-04-01 17:00:00+02', 'PRESALE', 200, 200, 6, true, '2027-04-02 00:00:00+02'),
('d0000000-0000-0000-0000-000000000096', 'a0000000-0000-0000-0000-000000000014', 'Fleetwood Mac - Farewell Tour', 'Fleetwood Mac final show at Red Rocks', 'Fleetwood Mac', 'CONCERT', '2027-05-10 19:00:00-06', '2027-05-10 17:00:00-06', 'PUBLISHED', 150, 150, 2, true, '2027-05-10 22:30:00-06'),
('d0000000-0000-0000-0000-000000000097', 'a0000000-0000-0000-0000-000000000004', 'Eve x Kenshi Yonezu - Collaboration Live', 'Two J-pop legends on one stage', 'Eve & Kenshi Yonezu', 'CONCERT', '2027-05-25 18:00:00+09', '2027-05-25 16:00:00+09', 'PUBLISHED', 200, 200, 4, true, '2027-05-25 21:30:00+09'),
('d0000000-0000-0000-0000-000000000098', 'a0000000-0000-0000-0000-000000000010', 'Shakira - Las Mujeres Ya No Lloran Tour', 'Shakira at Maracana', 'Shakira', 'CONCERT', '2027-06-14 21:00:00-03', '2027-06-14 19:00:00-03', 'PUBLISHED', 200, 200, 4, true, '2027-06-15 00:00:00-03'),
('d0000000-0000-0000-0000-000000000099', 'a0000000-0000-0000-0000-000000000009', 'Bad Bunny - Nadie Sabe Tour', 'Bad Bunny at Camp Nou Barcelona', 'Bad Bunny', 'CONCERT', '2027-07-12 21:00:00+02', '2027-07-12 18:00:00+02', 'PUBLISHED', 200, 200, 4, true, '2027-07-13 00:30:00+02'),
('d0000000-0000-0000-0000-000000000100', 'a0000000-0000-0000-0000-000000000005', 'Tones and I - Welcome to the Madhouse', 'Tones and I at Sydney Opera House', 'Tones and I', 'CONCERT', '2027-08-01 19:30:00+10', '2027-08-01 18:00:00+10', 'PUBLISHED', 150, 150, 2, false, '2027-08-01 22:00:00+10'),

-- Future SPORTS (15)
('d0000000-0000-0000-0000-000000000101', 'a0000000-0000-0000-0000-000000000006', 'FIFA Club World Cup Final 2026', 'Club World Cup final at Wembley', NULL, 'SPORTS', '2026-07-13 20:00:00+01', '2026-07-13 17:00:00+01', 'PRESALE', 200, 200, 4, true, '2026-07-13 23:00:00+01'),
('d0000000-0000-0000-0000-000000000102', 'a0000000-0000-0000-0000-000000000009', 'La Liga Opening Day 2026', 'Barcelona season opener at Camp Nou', NULL, 'SPORTS', '2026-08-15 21:00:00+02', '2026-08-15 18:00:00+02', 'ON_SALE', 200, 180, 4, true, '2026-08-15 23:00:00+02'),
('d0000000-0000-0000-0000-000000000103', 'a0000000-0000-0000-0000-000000000002', 'NBA Opening Night 2026', 'Season opener at Madison Square Garden', NULL, 'SPORTS', '2026-10-22 19:30:00-04', '2026-10-22 17:00:00-04', 'PUBLISHED', 200, 200, 6, true, '2026-10-22 22:30:00-04'),
('d0000000-0000-0000-0000-000000000104', 'a0000000-0000-0000-0000-000000000010', 'Copa America 2026 - Semi Final', 'Copa America semi-final at Maracana', NULL, 'SPORTS', '2026-07-09 20:00:00-03', '2026-07-09 17:00:00-03', 'PRESALE', 200, 200, 4, true, '2026-07-09 23:00:00-03'),
('d0000000-0000-0000-0000-000000000105', 'a0000000-0000-0000-0000-000000000008', 'Bundesliga Classic - Bayern vs Dortmund', 'Der Klassiker at Allianz Arena', NULL, 'SPORTS', '2026-11-07 18:30:00+01', '2026-11-07 15:00:00+01', 'ON_SALE', 200, 190, 4, true, '2026-11-07 20:30:00+01'),
('d0000000-0000-0000-0000-000000000106', 'a0000000-0000-0000-0000-000000000004', 'World Baseball Classic 2027', 'WBC at Tokyo Dome', NULL, 'SPORTS', '2027-03-20 18:00:00+09', '2027-03-20 15:00:00+09', 'PUBLISHED', 200, 200, 4, true, '2027-03-20 22:00:00+09'),
('d0000000-0000-0000-0000-000000000107', 'a0000000-0000-0000-0000-000000000003', 'Premier League - Arsenal vs Chelsea', 'London derby at O2 area', NULL, 'SPORTS', '2026-12-26 15:00:00+00', '2026-12-26 12:00:00+00', 'ON_SALE', 200, 170, 4, true, '2026-12-26 17:00:00+00'),
('d0000000-0000-0000-0000-000000000108', 'a0000000-0000-0000-0000-000000000007', 'Tour de France - Final Stage', 'Tour de France Paris finale', NULL, 'SPORTS', '2026-07-26 14:00:00+02', '2026-07-26 10:00:00+02', 'ON_SALE', 150, 150, 4, false, '2026-07-26 18:00:00+02'),
('d0000000-0000-0000-0000-000000000109', 'a0000000-0000-0000-0000-000000000012', 'Asian Games 2026 - Opening Ceremony', 'Asian Games opening in Seoul', NULL, 'SPORTS', '2026-09-19 20:00:00+09', '2026-09-19 17:00:00+09', 'PRESALE', 200, 200, 4, true, '2026-09-19 23:00:00+09'),
('d0000000-0000-0000-0000-000000000110', 'a0000000-0000-0000-0000-000000000011', 'SEA Games 2027 - Opening', 'Southeast Asian Games in Singapore', NULL, 'SPORTS', '2027-05-12 19:00:00+08', '2027-05-12 16:00:00+08', 'PUBLISHED', 200, 200, 6, true, '2027-05-12 22:00:00+08'),
('d0000000-0000-0000-0000-000000000111', 'a0000000-0000-0000-0000-000000000001', 'V-League Final 2026', 'Vietnamese football league final', NULL, 'SPORTS', '2026-11-28 19:00:00+07', '2026-11-28 17:00:00+07', 'ON_SALE', 200, 200, 6, true, '2026-11-28 21:30:00+07'),
('d0000000-0000-0000-0000-000000000112', 'a0000000-0000-0000-0000-000000000002', 'Boxing: Canelo vs Crawford', 'Super fight at Madison Square Garden', NULL, 'SPORTS', '2026-09-12 22:00:00-04', '2026-09-12 18:00:00-04', 'ON_SALE', 200, 180, 4, true, '2026-09-13 01:00:00-04'),
('d0000000-0000-0000-0000-000000000113', 'a0000000-0000-0000-0000-000000000006', 'NFL London 2026', 'NFL International Series at Wembley', NULL, 'SPORTS', '2026-10-11 14:30:00+01', '2026-10-11 11:00:00+01', 'ON_SALE', 200, 200, 6, true, '2026-10-11 17:30:00+01'),
('d0000000-0000-0000-0000-000000000114', 'a0000000-0000-0000-0000-000000000005', 'Cricket World Cup Final 2027', 'ICC Cricket World Cup final in Sydney', NULL, 'SPORTS', '2027-04-13 14:00:00+10', '2027-04-13 11:00:00+10', 'PUBLISHED', 200, 200, 4, true, '2027-04-13 22:00:00+10'),
('d0000000-0000-0000-0000-000000000115', 'a0000000-0000-0000-0000-000000000015', 'Wimbledon 2027 - Gentlemen''s Final', 'Tennis championships iconic final', NULL, 'SPORTS', '2027-07-11 14:00:00+01', '2027-07-11 11:00:00+01', 'PUBLISHED', 150, 150, 2, true, '2027-07-11 18:00:00+01'),

-- Future THEATER (10)
('d0000000-0000-0000-0000-000000000116', 'a0000000-0000-0000-0000-000000000013', 'Romeo et Juliette - Ballet de l''Opera', 'Classic ballet at Palais Garnier', NULL, 'THEATER', '2026-05-15 19:30:00+02', '2026-05-15 18:30:00+02', 'ON_SALE', 150, 120, 2, false, '2026-05-15 22:00:00+02'),
('d0000000-0000-0000-0000-000000000117', 'a0000000-0000-0000-0000-000000000005', 'Lion King Musical - Sydney', 'Disney''s Lion King on stage', NULL, 'THEATER', '2026-06-10 19:00:00+10', '2026-06-10 18:00:00+10', 'ON_SALE', 150, 100, 2, false, '2026-06-10 22:00:00+10'),
('d0000000-0000-0000-0000-000000000118', 'a0000000-0000-0000-0000-000000000002', 'Chicago - Broadway Revival', 'Chicago the musical revival', NULL, 'THEATER', '2026-07-20 19:30:00-04', '2026-07-20 18:30:00-04', 'ON_SALE', 100, 80, 2, false, '2026-07-20 22:00:00-04'),
('d0000000-0000-0000-0000-000000000119', 'a0000000-0000-0000-0000-000000000015', 'Hamlet - Royal Shakespeare Company', 'Shakespeare at Royal Albert Hall', NULL, 'THEATER', '2026-08-12 19:00:00+01', '2026-08-12 18:00:00+01', 'PUBLISHED', 150, 150, 2, false, '2026-08-12 22:30:00+01'),
('d0000000-0000-0000-0000-000000000120', 'a0000000-0000-0000-0000-000000000004', 'Kabuki - Special Performance', 'Traditional Japanese Kabuki theater', NULL, 'THEATER', '2026-09-18 14:00:00+09', '2026-09-18 13:00:00+09', 'ON_SALE', 100, 100, 2, false, '2026-09-18 17:00:00+09'),
('d0000000-0000-0000-0000-000000000121', 'a0000000-0000-0000-0000-000000000001', 'Ao Show - Vietnamese Bamboo Circus', 'Vietnamese contemporary circus', NULL, 'THEATER', '2026-10-05 20:00:00+07', '2026-10-05 19:00:00+07', 'ON_SALE', 100, 100, 4, false, '2026-10-05 22:00:00+07'),
('d0000000-0000-0000-0000-000000000122', 'a0000000-0000-0000-0000-000000000013', 'Notre-Dame de Paris - Musical', 'Musical based on Victor Hugo novel', NULL, 'THEATER', '2026-12-15 19:30:00+01', '2026-12-15 18:30:00+01', 'PUBLISHED', 150, 150, 2, false, '2026-12-15 22:30:00+01'),
('d0000000-0000-0000-0000-000000000123', 'a0000000-0000-0000-0000-000000000003', 'Matilda - West End', 'Roald Dahl''s Matilda musical', NULL, 'THEATER', '2027-01-20 19:00:00+00', '2027-01-20 18:00:00+00', 'PUBLISHED', 200, 200, 4, false, '2027-01-20 21:30:00+00'),
('d0000000-0000-0000-0000-000000000124', 'a0000000-0000-0000-0000-000000000011', 'Crazy Rich Asians - Musical', 'Singapore premiere of the musical adaptation', NULL, 'THEATER', '2027-03-08 19:30:00+08', '2027-03-08 18:30:00+08', 'PUBLISHED', 150, 150, 2, false, '2027-03-08 22:00:00+08'),
('d0000000-0000-0000-0000-000000000125', 'a0000000-0000-0000-0000-000000000012', 'Nanta - 30th Anniversary', 'Korean non-verbal comedy show', NULL, 'THEATER', '2027-04-15 20:00:00+09', '2027-04-15 19:00:00+09', 'PUBLISHED', 100, 100, 4, false, '2027-04-15 22:00:00+09'),

-- Future COMEDY (10)
('d0000000-0000-0000-0000-000000000126', 'a0000000-0000-0000-0000-000000000002', 'Kevin Hart - Reality Check Tour', 'Kevin Hart live at MSG', 'Kevin Hart', 'COMEDY', '2026-05-22 21:00:00-04', '2026-05-22 19:30:00-04', 'ON_SALE', 200, 130, 4, false, '2026-05-22 23:00:00-04'),
('d0000000-0000-0000-0000-000000000127', 'a0000000-0000-0000-0000-000000000003', 'Ricky Gervais - Mortality Tour', 'Ricky Gervais UK tour at O2', 'Ricky Gervais', 'COMEDY', '2026-06-18 20:00:00+01', '2026-06-18 19:00:00+01', 'ON_SALE', 200, 150, 4, false, '2026-06-18 22:00:00+01'),
('d0000000-0000-0000-0000-000000000128', 'a0000000-0000-0000-0000-000000000005', 'Jim Jefferies - Down Under Tour', 'Jim Jefferies returns to Australia', 'Jim Jefferies', 'COMEDY', '2026-07-05 20:30:00+10', '2026-07-05 19:30:00+10', 'ON_SALE', 150, 100, 2, false, '2026-07-05 22:30:00+10'),
('d0000000-0000-0000-0000-000000000129', 'a0000000-0000-0000-0000-000000000011', 'Russell Peters - Act Your Age', 'Russell Peters Asia tour', 'Russell Peters', 'COMEDY', '2026-08-14 20:00:00+08', '2026-08-14 19:00:00+08', 'ON_SALE', 200, 160, 4, false, '2026-08-14 22:00:00+08'),
('d0000000-0000-0000-0000-000000000130', 'a0000000-0000-0000-0000-000000000001', 'Tran Thanh x Truong Giang - Comedy Night 2026', 'Vietnamese comedy duo show', 'Tran Thanh', 'COMEDY', '2026-09-20 20:00:00+07', '2026-09-20 19:00:00+07', 'PUBLISHED', 200, 200, 4, false, '2026-09-20 22:30:00+07'),
('d0000000-0000-0000-0000-000000000131', 'a0000000-0000-0000-0000-000000000004', 'Atsuko Okatsuka - Full Grown Tour', 'Japanese-American comedian in Tokyo', 'Atsuko Okatsuka', 'COMEDY', '2026-10-25 20:00:00+09', '2026-10-25 19:00:00+09', 'PUBLISHED', 100, 100, 2, false, '2026-10-25 22:00:00+09'),
('d0000000-0000-0000-0000-000000000132', 'a0000000-0000-0000-0000-000000000015', 'Lee Mack - Live Again', 'Lee Mack at Royal Albert Hall', 'Lee Mack', 'COMEDY', '2026-11-20 20:00:00+00', '2026-11-20 19:00:00+00', 'ON_SALE', 150, 150, 2, false, '2026-11-20 22:00:00+00'),
('d0000000-0000-0000-0000-000000000133', 'a0000000-0000-0000-0000-000000000008', 'Sebastian Maniscalco - Nobody Does This', 'Stand-up comedy in Munich', 'Sebastian Maniscalco', 'COMEDY', '2027-01-10 20:00:00+01', '2027-01-10 19:00:00+01', 'PUBLISHED', 200, 200, 4, false, '2027-01-10 22:00:00+01'),
('d0000000-0000-0000-0000-000000000134', 'a0000000-0000-0000-0000-000000000012', 'Yoo Jae-suk - Comedy Special', 'Korea''s MC legend solo show', 'Yoo Jae-suk', 'COMEDY', '2027-02-22 19:00:00+09', '2027-02-22 18:00:00+09', 'PUBLISHED', 200, 200, 4, true, '2027-02-22 21:00:00+09'),
('d0000000-0000-0000-0000-000000000135', 'a0000000-0000-0000-0000-000000000007', 'Gad Elmaleh - Oh My Gad', 'French comedian at Stade de France', 'Gad Elmaleh', 'COMEDY', '2027-06-01 20:30:00+02', '2027-06-01 19:00:00+02', 'PUBLISHED', 200, 200, 4, false, '2027-06-01 22:30:00+02'),

-- Future FESTIVALS (10)
('d0000000-0000-0000-0000-000000000136', 'a0000000-0000-0000-0000-000000000006', 'BST Hyde Park 2026', 'British Summer Time festival', NULL, 'FESTIVAL', '2026-07-03 12:00:00+01', '2026-07-03 10:00:00+01', 'ON_SALE', 200, 160, 6, true, '2026-07-05 23:00:00+01'),
('d0000000-0000-0000-0000-000000000137', 'a0000000-0000-0000-0000-000000000014', 'Bonnaroo Music Festival 2026', 'Multi-day Tennessee music festival', NULL, 'FESTIVAL', '2026-06-11 12:00:00-05', '2026-06-11 10:00:00-05', 'ON_SALE', 200, 120, 6, true, '2026-06-14 23:00:00-05'),
('d0000000-0000-0000-0000-000000000138', 'a0000000-0000-0000-0000-000000000004', 'Summer Sonic Tokyo 2026', 'Japan''s premier summer music festival', NULL, 'FESTIVAL', '2026-08-17 11:00:00+09', '2026-08-17 09:00:00+09', 'ON_SALE', 200, 180, 4, false, '2026-08-18 22:00:00+09'),
('d0000000-0000-0000-0000-000000000139', 'a0000000-0000-0000-0000-000000000001', 'Hue Festival 2026', 'Cultural festival in Hue, Vietnam', NULL, 'FESTIVAL', '2026-04-25 08:00:00+07', '2026-04-25 07:00:00+07', 'ON_SALE', 200, 200, 6, false, '2026-04-30 22:00:00+07'),
('d0000000-0000-0000-0000-000000000140', 'a0000000-0000-0000-0000-000000000010', 'Lollapalooza Brazil 2026', 'Lollapalooza South American edition', NULL, 'FESTIVAL', '2026-03-27 12:00:00-03', '2026-03-27 10:00:00-03', 'ON_SALE', 200, 140, 6, true, '2026-03-29 23:00:00-03'),
('d0000000-0000-0000-0000-000000000141', 'a0000000-0000-0000-0000-000000000012', 'Waterbomb Seoul 2026', 'Water music festival in Korea', NULL, 'FESTIVAL', '2026-07-18 14:00:00+09', '2026-07-18 12:00:00+09', 'PRESALE', 200, 200, 4, true, '2026-07-19 22:00:00+09'),
('d0000000-0000-0000-0000-000000000142', 'a0000000-0000-0000-0000-000000000003', 'Wireless Festival 2026', 'Urban music festival at O2 London', NULL, 'FESTIVAL', '2026-07-10 13:00:00+01', '2026-07-10 11:00:00+01', 'ON_SALE', 200, 170, 6, true, '2026-07-12 23:00:00+01'),
('d0000000-0000-0000-0000-000000000143', 'a0000000-0000-0000-0000-000000000009', 'Primavera Sound Barcelona 2026', 'Indie and alternative music festival', NULL, 'FESTIVAL', '2026-06-04 14:00:00+02', '2026-06-04 12:00:00+02', 'ON_SALE', 200, 180, 4, false, '2026-06-06 04:00:00+02'),
('d0000000-0000-0000-0000-000000000144', 'a0000000-0000-0000-0000-000000000011', 'ZoukOut Singapore 2026', 'Asia''s biggest beach dance party', NULL, 'FESTIVAL', '2026-12-05 18:00:00+08', '2026-12-05 16:00:00+08', 'PUBLISHED', 200, 200, 4, true, '2026-12-06 06:00:00+08'),
('d0000000-0000-0000-0000-000000000145', 'a0000000-0000-0000-0000-000000000008', 'Oktoberfest Music Stage 2026', 'Live music at Oktoberfest Munich', NULL, 'FESTIVAL', '2026-09-19 12:00:00+02', '2026-09-19 10:00:00+02', 'ON_SALE', 200, 200, 6, false, '2026-10-04 22:00:00+02'),

-- Future CONFERENCES (5)
('d0000000-0000-0000-0000-000000000146', 'a0000000-0000-0000-0000-000000000002', 'TED2027', 'TED conference in New York', NULL, 'CONFERENCE', '2027-04-14 09:00:00-04', '2027-04-14 08:00:00-04', 'PUBLISHED', 100, 100, 1, false, '2027-04-18 18:00:00-04'),
('d0000000-0000-0000-0000-000000000147', 'a0000000-0000-0000-0000-000000000001', 'Techfest Vietnam 2026', 'National tech festival in HCMC', NULL, 'CONFERENCE', '2026-11-20 09:00:00+07', '2026-11-20 08:00:00+07', 'ON_SALE', 150, 150, 2, false, '2026-11-22 17:00:00+07'),
('d0000000-0000-0000-0000-000000000148', 'a0000000-0000-0000-0000-000000000004', 'Comiket 101', 'Comic Market in Tokyo Big Sight', NULL, 'CONFERENCE', '2026-12-29 10:00:00+09', '2026-12-29 09:00:00+09', 'ON_SALE', 200, 200, 2, true, '2026-12-30 17:00:00+09'),
('d0000000-0000-0000-0000-000000000149', 'a0000000-0000-0000-0000-000000000003', 'Web Summit 2026', 'World''s largest tech conference at O2', NULL, 'CONFERENCE', '2026-11-04 09:00:00+00', '2026-11-04 08:00:00+00', 'ON_SALE', 200, 180, 2, false, '2026-11-06 18:00:00+00'),
('d0000000-0000-0000-0000-000000000150', 'a0000000-0000-0000-0000-000000000012', 'G-Star Gaming Convention 2026', 'Korea''s biggest gaming expo', NULL, 'CONFERENCE', '2026-11-12 10:00:00+09', '2026-11-12 09:00:00+09', 'ON_SALE', 200, 200, 2, false, '2026-11-14 18:00:00+09')
ON CONFLICT (id) DO NOTHING;

-- ============================================================
-- 5. TICKET TIERS for new events (2 tiers each for all 150 events)
-- ============================================================
-- Using DO block to auto-generate ticket tiers for all new events
DO $$
DECLARE
    evt RECORD;
    tier_id_1 UUID;
    tier_id_2 UUID;
    vip_price DECIMAL;
    gen_price DECIMAL;
    vip_qty INTEGER;
    gen_qty INTEGER;
BEGIN
    FOR evt IN SELECT id, total_tickets, category FROM events WHERE id::text LIKE 'd0000000%'
        AND NOT EXISTS (SELECT 1 FROM ticket_tiers WHERE event_id = id) LOOP
        tier_id_1 := gen_random_uuid();
        tier_id_2 := gen_random_uuid();

        -- Price by category
        CASE evt.category
            WHEN 'CONCERT' THEN vip_price := 299.99; gen_price := 99.99;
            WHEN 'SPORTS' THEN vip_price := 249.99; gen_price := 79.99;
            WHEN 'THEATER' THEN vip_price := 199.99; gen_price := 69.99;
            WHEN 'COMEDY' THEN vip_price := 149.99; gen_price := 49.99;
            WHEN 'FESTIVAL' THEN vip_price := 399.99; gen_price := 149.99;
            WHEN 'CONFERENCE' THEN vip_price := 299.00; gen_price := 99.00;
            ELSE vip_price := 199.99; gen_price := 79.99;
        END CASE;

        vip_qty := GREATEST(evt.total_tickets / 4, 10);
        gen_qty := evt.total_tickets - vip_qty;

        INSERT INTO ticket_tiers (id, event_id, name, description, price, currency, total_quantity, available_quantity, max_per_user, sort_order)
        VALUES
            (tier_id_1, evt.id, 'VIP', 'VIP access with premium benefits', vip_price, 'USD', vip_qty, vip_qty, 2, 1),
            (tier_id_2, evt.id, 'General', 'General admission', gen_price, 'USD', gen_qty, gen_qty, 4, 2);
    END LOOP;
END $$;

-- ============================================================
-- 6. SEATS for new events (generate seats per tier)
-- ============================================================
DO $$
DECLARE
    evt RECORD;
    tier RECORD;
    rows_count INTEGER;
    seats_per_row INTEGER := 10;
BEGIN
    FOR evt IN SELECT e.id AS event_id, e.venue_id FROM events e WHERE e.id::text LIKE 'd0000000%'
        AND NOT EXISTS (SELECT 1 FROM seats WHERE event_id = e.id) LOOP
        FOR tier IN SELECT id, total_quantity, name FROM ticket_tiers WHERE event_id = evt.event_id LOOP
            rows_count := GREATEST(tier.total_quantity / seats_per_row, 1);
            INSERT INTO seats (venue_id, event_id, tier_id, section, row_name, seat_number, status)
            SELECT evt.venue_id, evt.event_id, tier.id,
                   tier.name, chr(64 + r), s, 'AVAILABLE'
            FROM generate_series(1, rows_count) r, generate_series(1, seats_per_row) s
            WHERE (r - 1) * seats_per_row + s <= tier.total_quantity;
        END LOOP;
    END LOOP;
END $$;

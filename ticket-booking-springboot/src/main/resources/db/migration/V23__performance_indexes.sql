-- V23: Performance optimization indexes
-- Composite indexes for frequently queried columns

-- Seats: commonly queried by (event_id, status) for seat selection
CREATE INDEX IF NOT EXISTS idx_seats_event_status ON seats(event_id, status);

-- Seats: queried by (event_id, tier_id, status) for auto seat selection
CREATE INDEX IF NOT EXISTS idx_seats_event_tier_status ON seats(event_id, tier_id, status);

-- Reservations: queried by (user_id, event_id, status) for ticket limit checks
CREATE INDEX IF NOT EXISTS idx_reservations_user_event_status ON reservations(user_id, event_id, status);

-- Payments: queried by (reservation_id, status) in payment flow and expiry service
CREATE INDEX IF NOT EXISTS idx_payments_reservation_status ON payments(reservation_id, status);

-- Tickets: queried by (user_id, event_id, status) for comment eligibility checks
CREATE INDEX IF NOT EXISTS idx_tickets_user_event_status ON tickets(user_id, event_id, status);

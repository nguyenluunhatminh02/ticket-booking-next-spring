-- Performance optimization indexes

-- Full-text search GIN index for events (avoids sequential scans)
CREATE INDEX IF NOT EXISTS idx_events_fulltext
    ON events USING gin(to_tsvector('english', COALESCE(name, '') || ' ' || COALESCE(artist_name, '') || ' ' || COALESCE(description, '')));

-- Dashboard aggregation indexes
CREATE INDEX IF NOT EXISTS idx_events_status ON events(status);
CREATE INDEX IF NOT EXISTS idx_payments_status ON payments(status);
CREATE INDEX IF NOT EXISTS idx_payments_completed_at ON payments(completed_at) WHERE status = 'COMPLETED';
CREATE INDEX IF NOT EXISTS idx_reservations_status ON reservations(status);

-- Ticket lookups for badge detection and user queries
CREATE INDEX IF NOT EXISTS idx_tickets_user_event ON tickets(user_id, event_id);
CREATE INDEX IF NOT EXISTS idx_tickets_event_status ON tickets(event_id, status);

-- Comment listing and ratings
CREATE INDEX IF NOT EXISTS idx_comments_event_parent ON comments(event_id, parent_id);

-- Check-in lookups
CREATE INDEX IF NOT EXISTS idx_checkins_event_successful ON check_ins(event_id, successful);
CREATE INDEX IF NOT EXISTS idx_checkins_ticket ON check_ins(ticket_id);

-- Organizer search and followers
CREATE INDEX IF NOT EXISTS idx_organizers_name ON organizers USING gin(to_tsvector('english', COALESCE(name, '') || ' ' || COALESCE(description, '')));
CREATE INDEX IF NOT EXISTS idx_organizer_followers_user ON organizer_followers(user_id, organizer_id);

-- Event scheduling
CREATE INDEX IF NOT EXISTS idx_event_schedules_event ON event_schedules(event_id);

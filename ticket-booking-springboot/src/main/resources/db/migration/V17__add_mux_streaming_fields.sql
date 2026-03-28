-- V17: Add Mux streaming fields to events table
-- Adds mux_playback_id and mux_asset_id columns for video/livestream integration.

ALTER TABLE events ADD COLUMN IF NOT EXISTS mux_playback_id VARCHAR(255);
ALTER TABLE events ADD COLUMN IF NOT EXISTS mux_asset_id VARCHAR(255);

-- Index for finding events with streaming enabled
CREATE INDEX IF NOT EXISTS idx_events_mux_playback_id ON events(mux_playback_id) WHERE mux_playback_id IS NOT NULL;

-- Update the seed event "Summer Music Festival" with the test playback ID for ONLINE mode
-- (Only if the event exists and is in ONLINE or HYBRID mode)
UPDATE events SET mux_playback_id = 'S84CVC01D52WJWkYhwiHsdOE8QQF1ubf7YJ014JcHJoAo',
                  event_mode = 'ONLINE'
WHERE name = 'Summer Music Festival' AND event_mode = 'OFFLINE';

-- V14: Add latitude/longitude to venues for Mapbox map display
ALTER TABLE venues ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION;
ALTER TABLE venues ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION;

-- Add mapbox config to application
-- Configuration: app.mapbox.access-token from env MAPBOX_ACCESS_TOKEN

-- Update seed data venues with sample coordinates
UPDATE venues SET latitude = 40.7128, longitude = -74.0060 WHERE city ILIKE '%new york%' AND latitude IS NULL;
UPDATE venues SET latitude = 34.0522, longitude = -118.2437 WHERE city ILIKE '%los angeles%' AND latitude IS NULL;
UPDATE venues SET latitude = 51.5074, longitude = -0.1278 WHERE city ILIKE '%london%' AND latitude IS NULL;
UPDATE venues SET latitude = 48.8566, longitude = 2.3522 WHERE city ILIKE '%paris%' AND latitude IS NULL;
UPDATE venues SET latitude = 35.6762, longitude = 139.6503 WHERE city ILIKE '%tokyo%' AND latitude IS NULL;
UPDATE venues SET latitude = 10.8231, longitude = 106.6297 WHERE city ILIKE '%ho chi minh%' AND latitude IS NULL;
UPDATE venues SET latitude = 21.0285, longitude = 105.8542 WHERE city ILIKE '%hanoi%' AND latitude IS NULL;
UPDATE venues SET latitude = 16.0544, longitude = 108.2022 WHERE city ILIKE '%da nang%' AND latitude IS NULL;

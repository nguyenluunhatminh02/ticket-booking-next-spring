-- V21: Seed Admin user for testing
-- Admin: admin@ticketbooking.com / Admin@123456
-- Password is bcrypt-hashed (strength 12)

-- Ensure password_hash column exists (was auto-created by Hibernate ddl-auto:update before)
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_hash VARCHAR(255);

-- Insert admin user (fixed UUID for referencing)
INSERT INTO users (id, email, password_hash, first_name, last_name, enabled, email_verified)
VALUES (
    '00000000-0000-0000-0000-000000000099',
    'admin@ticketbooking.com',
    '$2b$12$WYfsSFvBoObd8eJzRrr7CeKGPNwdvU/RSYXZyjyZeSXu86B63JA3O',
    'Admin',
    'TicketBox',
    TRUE,
    TRUE
) ON CONFLICT (email) DO NOTHING;

-- Assign ROLE_ADMIN and ROLE_USER to admin
INSERT INTO user_roles (user_id, role_id)
SELECT '00000000-0000-0000-0000-000000000099', r.id
FROM roles r WHERE r.name = 'ROLE_ADMIN'
ON CONFLICT DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT '00000000-0000-0000-0000-000000000099', r.id
FROM roles r WHERE r.name = 'ROLE_USER'
ON CONFLICT DO NOTHING;

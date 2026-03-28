ALTER TABLE login_attempts ADD COLUMN IF NOT EXISTS user_id UUID;
ALTER TABLE login_attempts ADD COLUMN IF NOT EXISTS device_info TEXT;
ALTER TABLE login_attempts ADD COLUMN IF NOT EXISTS failure_reason VARCHAR(255);
ALTER TABLE login_attempts ADD COLUMN IF NOT EXISTS attempted_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE login_attempts ADD CONSTRAINT fk_login_attempts_user 
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL;
UPDATE login_attempts SET ip_address = 'unknown' WHERE ip_address IS NULL;
ALTER TABLE login_attempts ALTER COLUMN ip_address SET NOT NULL;
CREATE INDEX IF NOT EXISTS idx_login_attempts_user ON login_attempts(user_id);
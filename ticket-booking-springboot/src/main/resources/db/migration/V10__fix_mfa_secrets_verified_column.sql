-- Add verified_at timestamp column to mfa_secrets (entity now has both verified boolean and verifiedAt timestamp)
ALTER TABLE mfa_secrets ADD COLUMN IF NOT EXISTS verified_at TIMESTAMP WITH TIME ZONE;

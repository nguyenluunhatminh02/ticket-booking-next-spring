-- Fix booking_audit_logs.resource_id type from VARCHAR to UUID to match entity mapping
ALTER TABLE booking_audit_logs
    ALTER COLUMN resource_id TYPE uuid USING resource_id::uuid;

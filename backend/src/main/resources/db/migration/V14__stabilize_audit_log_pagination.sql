DROP INDEX idx_audit_created ON audit_logs;
CREATE INDEX idx_audit_created_id ON audit_logs (created_at, id);

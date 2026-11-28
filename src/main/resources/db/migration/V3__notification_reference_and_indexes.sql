-- Migration V3: Add reference_id to notifications table and performance indexes
ALTER TABLE notifications ADD COLUMN reference_id BIGINT;

CREATE INDEX idx_notifications_user_unread ON notifications(user_id, is_read);
CREATE INDEX idx_notifications_user_created ON notifications(user_id, created_at DESC);

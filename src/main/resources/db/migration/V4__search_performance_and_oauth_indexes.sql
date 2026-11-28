-- ============================================================================
-- Migration V4: Search Performance, Geospatial & OAuth Index Hardening
-- ============================================================================

-- Search filter performance indexes
CREATE INDEX IF NOT EXISTS idx_athletes_sport ON athletes(sport);
CREATE INDEX IF NOT EXISTS idx_athletes_state ON athletes(state);
CREATE INDEX IF NOT EXISTS idx_athletes_age_group ON athletes(age_group);
CREATE INDEX IF NOT EXISTS idx_athletes_geo ON athletes(latitude, longitude);

-- Reel feed and interaction aggregation indexes
CREATE INDEX IF NOT EXISTS idx_reels_status_created ON reels(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_interactions_reel_type ON interactions(reel_id, type);

-- OAuth provider lookup index
CREATE INDEX IF NOT EXISTS idx_users_provider ON users(provider);

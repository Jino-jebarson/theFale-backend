CREATE TABLE IF NOT EXISTS huddle_follows (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    follower_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    followed_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_huddle_follow_pair UNIQUE (follower_id, followed_id),
    CONSTRAINT ck_huddle_follow_not_self CHECK (follower_id <> followed_id)
);

CREATE INDEX IF NOT EXISTS idx_huddle_follows_followed ON huddle_follows(followed_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_huddle_follows_follower ON huddle_follows(follower_id, created_at DESC);

ALTER TABLE huddle_posts ADD COLUMN IF NOT EXISTS repost_of UUID REFERENCES huddle_posts(id) ON DELETE SET NULL;
ALTER TABLE huddle_posts ADD COLUMN IF NOT EXISTS repost_note TEXT;

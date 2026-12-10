ALTER TABLE shift_claims
    ADD COLUMN IF NOT EXISTS claim_expires_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS timesheet_submitted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS no_show_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS reliability_strike_points INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS candidate_rating INTEGER,
    ADD COLUMN IF NOT EXISTS candidate_review TEXT,
    ADD COLUMN IF NOT EXISTS candidate_rated_at TIMESTAMPTZ;

ALTER TABLE shift_claims DROP CONSTRAINT IF EXISTS shift_claims_candidate_rating_check;
ALTER TABLE shift_claims ADD CONSTRAINT shift_claims_candidate_rating_check
    CHECK (candidate_rating IS NULL OR (candidate_rating >= 1 AND candidate_rating <= 5));
ALTER TABLE shift_claims DROP CONSTRAINT IF EXISTS shift_claims_reliability_strike_points_check;
ALTER TABLE shift_claims ADD CONSTRAINT shift_claims_reliability_strike_points_check
    CHECK (reliability_strike_points >= 0 AND reliability_strike_points <= 3);
ALTER TABLE shift_claims DROP CONSTRAINT IF EXISTS shift_claims_status_check;
ALTER TABLE shift_claims ADD CONSTRAINT shift_claims_status_check
    CHECK (status IN ('CLAIM_PENDING_ADMIN', 'CLAIMED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS', 'TIMESHEET_SUBMITTED', 'COMPLETED', 'NO_SHOW', 'CANCELLED', 'WITHDRAWN', 'DISPUTED', 'REJECTED', 'SLOT_FILLED', 'EXPIRED'));

ALTER TABLE candidate_profiles ADD COLUMN IF NOT EXISTS shift_access_blocked_until TIMESTAMPTZ;

-- Existing timesheets should not be held up by a migration; only new submissions
-- receive the 24-hour review clock.

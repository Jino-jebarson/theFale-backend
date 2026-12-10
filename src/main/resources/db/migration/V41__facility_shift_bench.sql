ALTER TABLE locum_shifts
    ADD COLUMN IF NOT EXISTS bench_priority_until TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS bench_priority_released_at TIMESTAMPTZ;

CREATE TABLE IF NOT EXISTS facility_shift_bench (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    facility_id UUID NOT NULL REFERENCES facility_profiles(id) ON DELETE CASCADE,
    candidate_id UUID NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    removed_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    removed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_facility_shift_bench_facility_candidate UNIQUE (facility_id, candidate_id),
    CONSTRAINT chk_facility_shift_bench_status CHECK (status IN ('ACTIVE', 'REMOVED_BY_FACILITY', 'REMOVED_BY_CANDIDATE'))
);

CREATE INDEX IF NOT EXISTS idx_facility_shift_bench_facility_status
    ON facility_shift_bench (facility_id, status);
CREATE INDEX IF NOT EXISTS idx_facility_shift_bench_candidate_status
    ON facility_shift_bench (candidate_id, status);

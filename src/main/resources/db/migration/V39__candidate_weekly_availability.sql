ALTER TABLE candidate_profiles
    ADD COLUMN IF NOT EXISTS weekly_availability TEXT;

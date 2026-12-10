ALTER TABLE job_applications
    ADD COLUMN IF NOT EXISTS resubmitted_at TIMESTAMPTZ;

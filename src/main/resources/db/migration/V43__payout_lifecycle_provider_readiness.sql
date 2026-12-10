ALTER TABLE wallet_transactions
    ADD COLUMN candidate_id UUID REFERENCES candidate_profiles(id),
    ADD COLUMN candidate_amount_paise BIGINT,
    ADD COLUMN payout_lifecycle_status VARCHAR(20),
    ADD COLUMN payout_provider VARCHAR(40),
    ADD COLUMN provider_reference VARCHAR(100),
    ADD COLUMN payout_batch_id UUID,
    ADD COLUMN payout_idempotency_key VARCHAR(100),
    ADD COLUMN payout_failure_reason TEXT,
    ADD COLUMN payout_updated_at TIMESTAMPTZ;

ALTER TABLE wallet_transactions
    ADD CONSTRAINT wallet_transactions_payout_lifecycle_check
    CHECK (payout_lifecycle_status IS NULL OR payout_lifecycle_status IN
        ('QUEUED', 'PROCESSING', 'PAID', 'FAILED', 'ON_HOLD', 'REVERSED'));

CREATE UNIQUE INDEX uq_wallet_provider_reference
    ON wallet_transactions(payout_provider, provider_reference)
    WHERE provider_reference IS NOT NULL;

CREATE UNIQUE INDEX uq_wallet_payout_idempotency_key
    ON wallet_transactions(payout_idempotency_key)
    WHERE payout_idempotency_key IS NOT NULL;

CREATE INDEX idx_wallet_payout_batch
    ON wallet_transactions(payout_batch_id)
    WHERE payout_batch_id IS NOT NULL;

CREATE INDEX idx_candidate_payout_lifecycle
    ON wallet_transactions(candidate_id, payout_lifecycle_status, payout_updated_at DESC)
    WHERE type = 'disbursement';

UPDATE wallet_transactions
SET candidate_id = shift_claim.candidate_id,
    candidate_amount_paise = round(shift_claim.net_amount * 100)::BIGINT,
    payout_lifecycle_status = CASE
        WHEN wallet_transactions.status = 'Completed' THEN 'PAID'
        WHEN wallet_transactions.status = 'Processing' THEN 'QUEUED'
        WHEN wallet_transactions.status = 'Refunded' THEN 'REVERSED'
        ELSE NULL
    END,
    payout_provider = CASE WHEN wallet_transactions.status = 'Completed' THEN 'MANUAL' ELSE NULL END,
    provider_reference = CASE WHEN wallet_transactions.status = 'Completed' THEN wallet_transactions.utr ELSE NULL END,
    payout_idempotency_key = CASE WHEN wallet_transactions.claim_id IS NOT NULL THEN 'shift-claim:' || wallet_transactions.claim_id::text ELSE NULL END,
    payout_updated_at = COALESCE(wallet_transactions.bank_disbursed_at, wallet_transactions.created_at)
FROM shift_claims shift_claim
WHERE wallet_transactions.type = 'disbursement'
  AND wallet_transactions.claim_id = shift_claim.id;

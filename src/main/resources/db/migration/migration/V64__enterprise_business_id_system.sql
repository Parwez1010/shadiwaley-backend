-- =============================================================================
-- Migration: V64__enterprise_business_id_system.sql
-- Description: Implement Qabiltu Enterprise Business ID System across 9 core entities
-- Format: QBL-{ENTITY_CODE}-{SEQUENCE_NUMBER} (min 6 digits, zero-padded, scalable beyond 999999)
-- =============================================================================

-- Helper function to format business IDs consistently
CREATE OR REPLACE FUNCTION qbl_format_business_id(prefix TEXT, seq_val BIGINT)
RETURNS TEXT AS $$
BEGIN
    RETURN 'QBL-' || prefix || '-' || LPAD(seq_val::text, GREATEST(6, LENGTH(seq_val::text)), '0');
END;
$$ LANGUAGE plpgsql IMMUTABLE;

-- -----------------------------------------------------------------------------
-- 1. user_profile -> QBL-PRF-000001 (reuses/populates display_id)
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_prf START WITH 1 INCREMENT BY 1;
ALTER TABLE user_profile ALTER COLUMN display_id TYPE VARCHAR(32);
ALTER TABLE user_profile ALTER COLUMN display_id SET DEFAULT qbl_format_business_id('PRF', nextval('seq_qbl_prf'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM user_profile
    WHERE display_id IS NULL OR display_id = ''
)
UPDATE user_profile p
SET display_id = qbl_format_business_id('PRF', ordered.rn)
FROM ordered
WHERE p.id = ordered.id;

ALTER TABLE user_profile ALTER COLUMN display_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_user_profile_display_id ON user_profile(display_id);

-- -----------------------------------------------------------------------------
-- 2. crm_case -> QBL-CRM-000001
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_crm START WITH 1 INCREMENT BY 1;
ALTER TABLE crm_case ADD COLUMN IF NOT EXISTS business_id VARCHAR(32);
ALTER TABLE crm_case ALTER COLUMN business_id SET DEFAULT qbl_format_business_id('CRM', nextval('seq_qbl_crm'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM crm_case
    WHERE business_id IS NULL OR business_id = ''
)
UPDATE crm_case c
SET business_id = qbl_format_business_id('CRM', ordered.rn)
FROM ordered
WHERE c.id = ordered.id;

ALTER TABLE crm_case ALTER COLUMN business_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_crm_case_business_id ON crm_case(business_id);

-- -----------------------------------------------------------------------------
-- 3. proposal -> QBL-PRP-000001
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_prp START WITH 1 INCREMENT BY 1;
ALTER TABLE proposal ADD COLUMN IF NOT EXISTS business_id VARCHAR(32);
ALTER TABLE proposal ALTER COLUMN business_id SET DEFAULT qbl_format_business_id('PRP', nextval('seq_qbl_prp'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM proposal
    WHERE business_id IS NULL OR business_id = ''
)
UPDATE proposal pr
SET business_id = qbl_format_business_id('PRP', ordered.rn)
FROM ordered
WHERE pr.id = ordered.id;

ALTER TABLE proposal ALTER COLUMN business_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_proposal_business_id ON proposal(business_id);

-- -----------------------------------------------------------------------------
-- 4. rishta_request -> QBL-RIS-000001
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_ris START WITH 1 INCREMENT BY 1;
ALTER TABLE rishta_request ADD COLUMN IF NOT EXISTS business_id VARCHAR(32);
ALTER TABLE rishta_request ALTER COLUMN business_id SET DEFAULT qbl_format_business_id('RIS', nextval('seq_qbl_ris'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM rishta_request
    WHERE business_id IS NULL OR business_id = ''
)
UPDATE rishta_request r
SET business_id = qbl_format_business_id('RIS', ordered.rn)
FROM ordered
WHERE r.id = ordered.id;

ALTER TABLE rishta_request ALTER COLUMN business_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_rishta_request_business_id ON rishta_request(business_id);

-- -----------------------------------------------------------------------------
-- 5. crm_match_recommendation -> QBL-REC-000001
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_rec START WITH 1 INCREMENT BY 1;
ALTER TABLE crm_match_recommendation ADD COLUMN IF NOT EXISTS business_id VARCHAR(32);
ALTER TABLE crm_match_recommendation ALTER COLUMN business_id SET DEFAULT qbl_format_business_id('REC', nextval('seq_qbl_rec'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM crm_match_recommendation
    WHERE business_id IS NULL OR business_id = ''
)
UPDATE crm_match_recommendation rec
SET business_id = qbl_format_business_id('REC', ordered.rn)
FROM ordered
WHERE rec.id = ordered.id;

ALTER TABLE crm_match_recommendation ALTER COLUMN business_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_crm_match_recommendation_business_id ON crm_match_recommendation(business_id);

-- -----------------------------------------------------------------------------
-- 6. crm_follow_up -> QBL-FUP-000001
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_fup START WITH 1 INCREMENT BY 1;
ALTER TABLE crm_follow_up ADD COLUMN IF NOT EXISTS business_id VARCHAR(32);
ALTER TABLE crm_follow_up ALTER COLUMN business_id SET DEFAULT qbl_format_business_id('FUP', nextval('seq_qbl_fup'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM crm_follow_up
    WHERE business_id IS NULL OR business_id = ''
)
UPDATE crm_follow_up f
SET business_id = qbl_format_business_id('FUP', ordered.rn)
FROM ordered
WHERE f.id = ordered.id;

ALTER TABLE crm_follow_up ALTER COLUMN business_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_crm_follow_up_business_id ON crm_follow_up(business_id);

-- -----------------------------------------------------------------------------
-- 7. employee_account -> QBL-EMP-000001
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_emp START WITH 1 INCREMENT BY 1;
ALTER TABLE employee_account ADD COLUMN IF NOT EXISTS business_id VARCHAR(32);
ALTER TABLE employee_account ALTER COLUMN business_id SET DEFAULT qbl_format_business_id('EMP', nextval('seq_qbl_emp'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM employee_account
    WHERE business_id IS NULL OR business_id = ''
)
UPDATE employee_account emp
SET business_id = qbl_format_business_id('EMP', ordered.rn)
FROM ordered
WHERE emp.id = ordered.id;

ALTER TABLE employee_account ALTER COLUMN business_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_employee_account_business_id ON employee_account(business_id);

-- -----------------------------------------------------------------------------
-- 8. payment_transaction -> QBL-PAY-000001
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_pay START WITH 1 INCREMENT BY 1;
ALTER TABLE payment_transaction ADD COLUMN IF NOT EXISTS business_id VARCHAR(32);
ALTER TABLE payment_transaction ALTER COLUMN business_id SET DEFAULT qbl_format_business_id('PAY', nextval('seq_qbl_pay'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM payment_transaction
    WHERE business_id IS NULL OR business_id = ''
)
UPDATE payment_transaction pt
SET business_id = qbl_format_business_id('PAY', ordered.rn)
FROM ordered
WHERE pt.id = ordered.id;

ALTER TABLE payment_transaction ALTER COLUMN business_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_payment_transaction_business_id ON payment_transaction(business_id);

-- -----------------------------------------------------------------------------
-- 9. family_subscription -> QBL-SUB-000001
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_sub START WITH 1 INCREMENT BY 1;
ALTER TABLE family_subscription ADD COLUMN IF NOT EXISTS business_id VARCHAR(32);
ALTER TABLE family_subscription ALTER COLUMN business_id SET DEFAULT qbl_format_business_id('SUB', nextval('seq_qbl_sub'));

WITH ordered AS (
    SELECT id, ROW_NUMBER() OVER (ORDER BY created_at ASC NULLS LAST, id ASC) AS rn
    FROM family_subscription
    WHERE business_id IS NULL OR business_id = ''
)
UPDATE family_subscription sub
SET business_id = qbl_format_business_id('SUB', ordered.rn)
FROM ordered
WHERE sub.id = ordered.id;

ALTER TABLE family_subscription ALTER COLUMN business_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_family_subscription_business_id ON family_subscription(business_id);

-- -----------------------------------------------------------------------------
-- Align all sequences to max(id) or initialize to 1
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    rec RECORD;
    m BIGINT;
BEGIN
    FOR rec IN 
        SELECT 'seq_qbl_prf' AS seq, 'user_profile' AS tbl, 'display_id' AS col, 'PRF' AS prefix UNION ALL
        SELECT 'seq_qbl_crm', 'crm_case', 'business_id', 'CRM' UNION ALL
        SELECT 'seq_qbl_prp', 'proposal', 'business_id', 'PRP' UNION ALL
        SELECT 'seq_qbl_ris', 'rishta_request', 'business_id', 'RIS' UNION ALL
        SELECT 'seq_qbl_rec', 'crm_match_recommendation', 'business_id', 'REC' UNION ALL
        SELECT 'seq_qbl_fup', 'crm_follow_up', 'business_id', 'FUP' UNION ALL
        SELECT 'seq_qbl_emp', 'employee_account', 'business_id', 'EMP' UNION ALL
        SELECT 'seq_qbl_pay', 'payment_transaction', 'business_id', 'PAY' UNION ALL
        SELECT 'seq_qbl_sub', 'family_subscription', 'business_id', 'SUB'
    LOOP
        EXECUTE format('SELECT MAX(SUBSTRING(%I FROM ''^QBL-' || rec.prefix || '-([0-9]+)$'')::bigint) FROM %I WHERE %I ~ ''^QBL-' || rec.prefix || '-[0-9]+$''', rec.col, rec.tbl, rec.col) INTO m;
        IF m IS NOT NULL AND m > 0 THEN
            PERFORM setval(rec.seq, m, true);
        ELSE
            PERFORM setval(rec.seq, 1, false);
        END IF;
    END LOOP;
END;
$$;

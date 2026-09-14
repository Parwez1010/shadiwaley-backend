-- Expand first. V61 deliberately stops if historical purchased terms need reconciliation.
-- V58 used ADD COLUMN IF NOT EXISTS: an already-existing nullable column is not
-- backfilled or made NOT NULL by that statement. Validate the sellable catalog
-- explicitly rather than inventing missing amounts, billing types or entitlements.
DO $$ DECLARE report TEXT;
BEGIN
    SELECT string_agg(format('%s (%s): %s', p.code, p.id, array_to_string(issues.fields, ', ')), E'\n' ORDER BY p.code, p.id)
    INTO report
    FROM revenue_plan p
    CROSS JOIN LATERAL (SELECT array_remove(ARRAY[
        CASE WHEN p.active IS NULL THEN 'active' END,
        CASE WHEN p.id IS NULL THEN 'id' END,
        CASE WHEN p.code IS NULL OR trim(p.code) = '' THEN 'code' END,
        CASE WHEN p.name IS NULL OR trim(p.name) = '' THEN 'name' END,
        CASE WHEN p.price IS NULL OR p.price < 0 OR p.price > 9999999999.99 THEN 'price' END,
        CASE WHEN p.currency IS NULL OR trim(p.currency) = '' OR length(p.currency) > 10 THEN 'currency' END,
        CASE WHEN p.duration_days IS NOT NULL AND p.duration_days <= 0 THEN 'duration_days' END,
        CASE WHEN p.billing_type IS NULL OR p.billing_type NOT IN ('FREE','MONTHLY','ONE_TIME') THEN 'billing_type' END,
        CASE WHEN p.rishta_requests_per_month IS NULL OR p.rishta_requests_per_month < -1 THEN 'rishta_requests_per_month' END,
        CASE WHEN p.profiles_per_week IS NULL OR p.profiles_per_week < -1 THEN 'profiles_per_week' END,
        CASE WHEN p.browse_profiles IS NULL THEN 'browse_profiles' END,
        CASE WHEN p.family_chat IS NULL THEN 'family_chat' END,
        CASE WHEN p.autopilot_dispatch IS NULL THEN 'autopilot_dispatch' END,
        CASE WHEN p.dedicated_crm IS NULL THEN 'dedicated_crm' END,
        CASE WHEN p.meeting_coordination IS NULL THEN 'meeting_coordination' END,
        CASE WHEN p.priority_profile_review IS NULL THEN 'priority_profile_review' END
    ], NULL) AS fields) issues
    WHERE p.active IS NOT FALSE AND cardinality(issues.fields) > 0;
    IF report IS NOT NULL THEN
        RAISE EXCEPTION 'V60 active catalog requires explicit reconciliation. No defaults inferred.%', E'\n' || report;
    END IF;
END $$;

CREATE TABLE revenue_plan_version (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id UUID NOT NULL REFERENCES revenue_plan(id),
    version_number INTEGER NOT NULL CHECK (version_number > 0),
    amount NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    currency VARCHAR(10) NOT NULL,
    duration_days INTEGER CHECK (duration_days IS NULL OR duration_days > 0),
    billing_type VARCHAR(20) NOT NULL CHECK (billing_type IN ('FREE','MONTHLY','ONE_TIME')),
    features TEXT,
    rishta_requests_per_month INTEGER NOT NULL CHECK (rishta_requests_per_month >= -1),
    profiles_per_week INTEGER NOT NULL CHECK (profiles_per_week >= -1),
    browse_profiles BOOLEAN NOT NULL,
    family_chat BOOLEAN NOT NULL,
    autopilot_dispatch BOOLEAN NOT NULL,
    dedicated_crm BOOLEAN NOT NULL,
    meeting_coordination BOOLEAN NOT NULL,
    priority_profile_review BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by_employee_id UUID REFERENCES employee_account(id),
    change_reason TEXT NOT NULL CHECK (length(trim(change_reason)) > 0),
    UNIQUE (plan_id, version_number),
    UNIQUE (plan_id, id)
);

-- V57/V58 retired the six legacy plans. Preserve inactive revenue_plan rows and
-- references verbatim, without inventing a version from incomplete legacy data.
-- In particular, V54's "monthly" descriptions do not establish ONE_TIME billing
-- for those purchases merely because V58 later introduced that column default.
-- Only active catalog offers are seeded. V61 still requires explicit historical
-- purchase attestation; neither active nor inactive purchases are linked here.
INSERT INTO revenue_plan_version (plan_id, version_number, amount, currency, duration_days,
    billing_type, features, rishta_requests_per_month, profiles_per_week, browse_profiles,
    family_chat, autopilot_dispatch, dedicated_crm, meeting_coordination, priority_profile_review, change_reason)
SELECT id, 1, price, currency, duration_days, billing_type, features,
    rishta_requests_per_month, profiles_per_week, browse_profiles, family_chat, autopilot_dispatch,
    dedicated_crm, meeting_coordination, priority_profile_review, 'Catalog snapshot at pricing cutover'
FROM revenue_plan WHERE active = true;

ALTER TABLE revenue_plan ADD COLUMN current_version_id UUID;
UPDATE revenue_plan p SET current_version_id = v.id FROM revenue_plan_version v WHERE v.plan_id = p.id;
ALTER TABLE revenue_plan ADD CONSTRAINT fk_current_plan_version
    FOREIGN KEY (id, current_version_id) REFERENCES revenue_plan_version(plan_id, id);
ALTER TABLE revenue_plan ADD CONSTRAINT ck_active_plan_version CHECK (NOT active OR current_version_id IS NOT NULL);

ALTER TABLE user_account ADD COLUMN entitlement_revision BIGINT NOT NULL DEFAULT 0 CHECK (entitlement_revision >= 0);
ALTER TABLE family_subscription ADD COLUMN plan_version_id UUID;
-- Old checkouts cannot supersede access after the cutover without explicit reconciliation.
ALTER TABLE family_subscription ADD COLUMN checkout_revision BIGINT NOT NULL DEFAULT -1;
ALTER TABLE family_subscription ADD CONSTRAINT fk_subscription_plan_version
    FOREIGN KEY (plan_id, plan_version_id) REFERENCES revenue_plan_version(plan_id, id);

CREATE FUNCTION reject_plan_version_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Plan versions are immutable; publish a new version';
END;
$$;
CREATE TRIGGER immutable_plan_version BEFORE UPDATE OR DELETE ON revenue_plan_version
    FOR EACH ROW EXECUTE FUNCTION reject_plan_version_mutation();

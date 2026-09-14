-- Requires maintenance mode: old application writers must not run during this cutover.
-- Ambiguous cases are reported with identifiers and leave this entire migration rolled back.
CREATE TEMP TABLE subscription_cutover_issues (issue TEXT, record_id UUID) ON COMMIT DROP;
INSERT INTO subscription_cutover_issues
SELECT 'legacy_subscription_requires_review', l.id FROM subscription l
WHERE NOT EXISTS (SELECT 1 FROM family_subscription s WHERE s.id = l.id AND s.user_account_id = l.user_account_id
    AND s.plan_id = l.plan_id AND s.plan_code = l.plan_code_snapshot
    AND s.amount = l.amount_paid AND s.currency = l.currency);
INSERT INTO subscription_cutover_issues
SELECT 'paid_purchase_terms_not_attested', id FROM family_subscription
WHERE plan_code <> 'FREE_ONBOARDING' AND plan_version_id IS NULL;
INSERT INTO subscription_cutover_issues
SELECT 'duplicate_current_account', user_account_id FROM family_subscription
WHERE current_subscription GROUP BY user_account_id HAVING count(*) > 1;
INSERT INTO subscription_cutover_issues
SELECT 'subscription_profile_ownership_mismatch', s.id FROM family_subscription s
JOIN user_profile p ON p.id = s.user_profile_id WHERE p.user_account_id <> s.user_account_id;
INSERT INTO subscription_cutover_issues
SELECT 'payment_purchase_mismatch', p.id FROM payment_transaction p JOIN family_subscription s ON s.id = p.subscription_id
WHERE p.user_account_id <> s.user_account_id OR p.user_profile_id <> s.user_profile_id
   OR p.currency <> s.currency OR p.amount <> s.amount;
INSERT INTO subscription_cutover_issues
SELECT 'paid_subscription_without_exact_payment_evidence', s.id FROM family_subscription s
WHERE s.payment_status = 'PAID' AND (s.amount <= 0 OR
    (SELECT count(*) FROM payment_transaction p WHERE p.subscription_id = s.id AND p.payment_status = 'PAID'
       AND p.amount = s.amount AND p.currency = s.currency AND p.paid_at IS NOT NULL) <> 1);
INSERT INTO subscription_cutover_issues
SELECT 'paid_payment_subscription_state_mismatch', p.id FROM payment_transaction p JOIN family_subscription s ON s.id = p.subscription_id
WHERE p.payment_status = 'PAID' AND s.payment_status NOT IN ('PAID', 'REFUNDED');
INSERT INTO subscription_cutover_issues
SELECT 'active_paid_dates_missing', id FROM family_subscription
WHERE subscription_status = 'ACTIVE' AND payment_status = 'PAID' AND start_at IS NULL;
INSERT INTO subscription_cutover_issues
SELECT 'possibly_displaced_paid_access_requires_review', s.id FROM family_subscription s
WHERE s.payment_status = 'PAID' AND NOT s.current_subscription
  AND (s.end_at IS NULL OR s.end_at > now())
  AND NOT EXISTS (SELECT 1 FROM family_subscription c WHERE c.user_account_id = s.user_account_id
      AND c.current_subscription AND c.subscription_status = 'ACTIVE' AND c.payment_status = 'PAID');
INSERT INTO subscription_cutover_issues
SELECT 'duplicate_gateway_order', min(id::text)::uuid FROM payment_transaction
WHERE gateway_order_id IS NOT NULL GROUP BY gateway_provider, gateway_order_id HAVING count(*) > 1;
INSERT INTO subscription_cutover_issues
SELECT 'duplicate_gateway_payment', min(id::text)::uuid FROM payment_transaction
WHERE gateway_payment_id IS NOT NULL GROUP BY gateway_provider, gateway_payment_id HAVING count(*) > 1;
INSERT INTO subscription_cutover_issues
SELECT 'gateway_provider_missing', id FROM payment_transaction
WHERE (gateway_order_id IS NOT NULL OR gateway_payment_id IS NOT NULL) AND gateway_provider IS NULL;
INSERT INTO subscription_cutover_issues
SELECT 'version_snapshot_mismatch', s.id FROM family_subscription s JOIN revenue_plan_version v ON v.id = s.plan_version_id
WHERE s.amount <> v.amount OR s.currency <> v.currency;
INSERT INTO subscription_cutover_issues
SELECT 'invalid_free_purchase', id FROM family_subscription
WHERE plan_code = 'FREE_ONBOARDING' AND (amount <> 0 OR payment_status <> 'NOT_REQUIRED');

DO $$ DECLARE report TEXT;
BEGIN
    SELECT string_agg(issue || ':' || record_id, E'\n' ORDER BY issue, record_id) INTO report FROM subscription_cutover_issues;
    IF report IS NOT NULL THEN
        RAISE EXCEPTION 'Subscription cutover requires explicit reconciliation. No V61 changes applied.%', E'\n' || report;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM revenue_plan p JOIN revenue_plan_version v ON v.id = p.current_version_id
                   WHERE p.code = 'FREE_ONBOARDING' AND p.active AND v.amount = 0 AND v.duration_days IS NULL
                   AND NOT v.browse_profiles AND NOT v.family_chat AND NOT v.autopilot_dispatch
                   AND NOT v.dedicated_crm AND NOT v.meeting_coordination AND NOT v.priority_profile_review
                   AND v.rishta_requests_per_month = 0 AND v.profiles_per_week = 0) THEN
        RAISE EXCEPTION 'Expected zero-cost onboarding-only FREE plan is not configured; review before cutover';
    END IF;
END $$;

-- FREE is the explicitly defined onboarding baseline, with no paid privileges.
UPDATE family_subscription s SET plan_version_id = p.current_version_id
FROM revenue_plan p WHERE p.id = s.plan_id AND s.plan_code = 'FREE_ONBOARDING' AND s.plan_version_id IS NULL;
UPDATE family_subscription SET subscription_status = CASE WHEN payment_status = 'FAILED' THEN 'PAYMENT_FAILED' ELSE 'PAYMENT_PENDING' END,
    current_subscription = false, start_at = NULL, end_at = NULL
WHERE payment_status IN ('PENDING', 'FAILED') AND subscription_status IN ('ACTIVE','PAYMENT_PENDING','PAYMENT_FAILED');
UPDATE family_subscription SET current_subscription = false WHERE subscription_status <> 'ACTIVE';
UPDATE family_subscription SET current_subscription = false, subscription_status = 'EXPIRED'
WHERE current_subscription AND end_at IS NOT NULL AND end_at <= now();

INSERT INTO family_subscription (user_account_id, user_profile_id, plan_id, plan_version_id, plan_code, plan_name,
    amount, currency, subscription_status, payment_status, start_at, current_subscription, source, note, checkout_revision)
SELECT p.user_account_id, p.id, r.id, r.current_version_id, r.code, r.name, 0, v.currency,
    'ACTIVE', 'NOT_REQUIRED', now(), true, 'FAMILY_ONBOARDING', 'Free onboarding baseline at entitlement cutover', 0
FROM user_profile p CROSS JOIN revenue_plan r JOIN revenue_plan_version v ON v.id = r.current_version_id
WHERE r.code = 'FREE_ONBOARDING' AND NOT EXISTS
    (SELECT 1 FROM family_subscription s WHERE s.user_account_id = p.user_account_id AND s.current_subscription);

ALTER TABLE family_subscription ALTER COLUMN plan_version_id SET NOT NULL;
ALTER TABLE family_subscription ALTER COLUMN current_subscription SET DEFAULT false;
CREATE UNIQUE INDEX uq_family_subscription_current_user ON family_subscription(user_account_id) WHERE current_subscription;
ALTER TABLE family_subscription ADD CONSTRAINT ck_current_active CHECK (NOT current_subscription OR subscription_status = 'ACTIVE');
ALTER TABLE family_subscription ADD CONSTRAINT ck_active_verified CHECK (subscription_status <> 'ACTIVE' OR
    (start_at IS NOT NULL AND ((plan_code = 'FREE_ONBOARDING' AND amount = 0 AND payment_status = 'NOT_REQUIRED')
      OR (plan_code <> 'FREE_ONBOARDING' AND amount > 0 AND payment_status = 'PAID'))));
ALTER TABLE family_subscription ADD CONSTRAINT ck_pending_noncurrent CHECK (subscription_status NOT IN ('PAYMENT_PENDING','PAYMENT_FAILED')
    OR (NOT current_subscription AND start_at IS NULL AND end_at IS NULL));
ALTER TABLE family_subscription ADD CONSTRAINT ck_subscription_dates CHECK (end_at IS NULL OR (start_at IS NOT NULL AND end_at > start_at));
ALTER TABLE payment_transaction ADD CONSTRAINT ck_gateway_provider CHECK
    ((gateway_order_id IS NULL AND gateway_payment_id IS NULL) OR gateway_provider IS NOT NULL);
CREATE UNIQUE INDEX uq_payment_gateway_order ON payment_transaction(gateway_provider, gateway_order_id) WHERE gateway_order_id IS NOT NULL;
CREATE UNIQUE INDEX uq_payment_gateway_payment ON payment_transaction(gateway_provider, gateway_payment_id) WHERE gateway_payment_id IS NOT NULL;

CREATE FUNCTION protect_subscription_purchase() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND ROW(NEW.user_account_id, NEW.user_profile_id, NEW.plan_id, NEW.plan_version_id,
        NEW.plan_code, NEW.plan_name, NEW.amount, NEW.currency, NEW.checkout_revision)
        IS DISTINCT FROM ROW(OLD.user_account_id, OLD.user_profile_id, OLD.plan_id, OLD.plan_version_id,
        OLD.plan_code, OLD.plan_name, OLD.amount, OLD.currency, OLD.checkout_revision) THEN
        RAISE EXCEPTION 'Purchased subscription terms are immutable';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM revenue_plan_version v JOIN revenue_plan p ON p.id = v.plan_id
       WHERE v.id = NEW.plan_version_id AND v.plan_id = NEW.plan_id AND v.amount = NEW.amount
         AND v.currency = NEW.currency AND p.code = NEW.plan_code) THEN
        RAISE EXCEPTION 'Subscription snapshot does not match purchased version';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM user_profile WHERE id = NEW.user_profile_id AND user_account_id = NEW.user_account_id) THEN
        RAISE EXCEPTION 'Subscription profile does not belong to account';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER immutable_subscription_purchase BEFORE INSERT OR UPDATE ON family_subscription
    FOR EACH ROW EXECUTE FUNCTION protect_subscription_purchase();

CREATE FUNCTION protect_payment_purchase() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND ROW(NEW.subscription_id, NEW.user_account_id, NEW.user_profile_id, NEW.amount, NEW.currency)
        IS DISTINCT FROM ROW(OLD.subscription_id, OLD.user_account_id, OLD.user_profile_id, OLD.amount, OLD.currency) THEN
        RAISE EXCEPTION 'Payment purchase association and amount are immutable';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM family_subscription s WHERE s.id = NEW.subscription_id
        AND s.user_account_id = NEW.user_account_id AND s.user_profile_id = NEW.user_profile_id
        AND s.amount = NEW.amount AND s.currency = NEW.currency) THEN
        RAISE EXCEPTION 'Payment does not match purchased subscription';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER immutable_payment_purchase BEFORE INSERT OR UPDATE ON payment_transaction
    FOR EACH ROW EXECUTE FUNCTION protect_payment_purchase();

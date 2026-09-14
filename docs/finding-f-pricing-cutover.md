# Finding F and pricing foundation

Entitlements belong to `user_account` (the family), not independently to a profile.
`UserProfile.userAccount` is one-to-one and V27 makes `user_profile.user_account_id`
unique. All entitlement writes lock that account; V61 enforces one current row per
`family_subscription.user_account_id`.

## Purchase behavior

- FREE is a persisted ACTIVE / NOT_REQUIRED subscription, with no payment row.
  Registration provisions it; subsequent provisioning is idempotent and cannot
  downgrade valid paid access. Expired paid access is rejected on every read;
  the customer subscription endpoint provisions the FREE fallback under lock.
- Paid assignment/checkout is PAYMENT_PENDING and non-current, with no dates.
- Amount and currency are NUMERIC/BigDecimal snapshots. Duration and feature
  terms come from the immutable purchased `plan_version_id`, never today's catalog.
- Razorpay fulfillment requires server signature verification plus a fetched
  captured payment matching the stored order, amount and currency. Conversion to
  paise is exact and rejects fractional paise; this phase supports INR checkout.
- Authorized full manual payment uses the same activation/replacement transaction.
  Manual requests cannot claim the Razorpay payment mode to bypass verification.
- Gateway network calls happen outside the activation locks. A pending payment is
  committed before order creation, using its UUID as receipt/correlation. Timeouts
  retain that record for investigation; this phase does not blindly recreate an
  uncertain remote order or add automatic reconciliation.

## Supersession

A purchase captures the family's `entitlement_revision` under the account lock.
Every first successful paid activation increments that revision. Ordinary account
updates cannot overwrite it. An intervening paid activation makes **all** previous
pending purchases stale, even if one of those purchases was created later than the
winning purchase. This deliberately favors preserving already-activated access.

A verified payment for a stale purchase is recorded PAID, with its subscription
CANCELLED/non-current and an admin-review note. It does not change access or get
activation dates. Duplicate success returns the stored outcome; it never restarts
a duration or reactivates an older purchase. There is no automatic refund,
proration, stacking or delayed renewal in this phase.

## Production cutover

Use a backup and maintenance window; do not run old application writers alongside
the new constraints. Do not edit V1–V59. Test this against a restored database first.

1. V60 adds the append-only catalog versions and nullable purchase links. It seeds
   active catalog versions only, **not inferred historical purchases**. Inactive
   plans keep every existing catalog field unchanged and have no automatically
   created version/current-version pointer. V57/V58 explicitly retired the six
   V34/V54 legacy offers; V54's monthly descriptions and zero-duration ELITE offer
   do not justify treating their purchases as V58's later ONE_TIME default.
   V58's ADD COLUMN IF NOT EXISTS also leaves previously existing nullable columns
   untouched. V60 therefore reports missing/invalid required active fields rather
   than defaulting billing type, amount, duration or entitlement flags. Nullable
   feature descriptions remain nullable; NULL duration remains no expiry. Active
   zero/negative durations require review rather than conversion to no expiry.
2. V61 reports ambiguous records by issue and UUID, aborting its whole transaction.
   V60 remains applied. Paid purchases without an explicitly attested historical
   version, duplicate current subscriptions/gateway IDs, mismatched payment evidence
   or ownership, and potentially displaced paid access block cutover.
3. For each reported purchase, review receipts, accepted order terms and historical
   records. If terms exactly match an existing version, link that version. Otherwise
   insert a historical version with the evidenced amount, currency, duration and
   features, a unique version number, and a reconciliation reason; do not switch
   the catalog's current pointer. The publisher allocates above the highest version
   number, including historical versions. Do not copy today's features just because
   the plan code matches. If evidence is unavailable, leave cutover blocked.
4. For legacy `subscription` rows, explicitly reconcile to a `family_subscription`
   row with the same UUID and matching account, plan, code, amount and currency;
   retain the legacy row as history. Verify dates and payment evidence as part of
   that reconciliation. No historical rows or financial records are auto-deleted.
5. Resolve conflicting current/access states from evidence. Do not pick the newest
   row by timestamp or reactivate cancelled rows indiscriminately. If no restoration
   can be established, obtain an explicit operational resolution before changing data.
6. Rerun migration. V61 safely normalizes attested unpaid checkout rows to pending/
   non-current, clears expired access, provisions the documented onboarding-only
   FREE baseline for profiles without current access, and installs invariants.
7. Verify representative families, payment totals and current-row counts before
   opening traffic. V60 gives old checkouts revision -1; they cannot silently
   activate after cutover. A later verified payment is retained for admin review.

Keep any reconciliation SQL/evidence with the deployment record. Never bypass the
preflight by inventing terms or changing a paid status without evidence. Rollback
must preserve newly recorded purchases; reverting to the old writers is unsafe.

## Publish a price without SQL or deployment

ADMIN/SUPER_ADMIN:

```http
GET /api/v1/admin/revenue/plans/SIX_MONTH_999/versions
POST /api/v1/admin/revenue/plans/SIX_MONTH_999/versions
Content-Type: application/json

{
  "expectedCurrentVersionId": "<current version UUID>",
  "amount": 1199.00,
  "currency": "INR",
  "changeReason": "New customer price"
}
```

This price-only endpoint inherits duration/features, inserts an immutable version,
atomically changes the pointer, and records the actor and audit event. A stale
expected version returns HTTP 409. Existing purchase snapshots remain unchanged.
FREE must remain zero; paid prices must remain positive. Existing plan IDs/codes
remain stable, including numeric suffixes. No code/SQL changes are needed for
ordinary future price changes. UI, scheduled publication and editable terms are deferred.

Plan and order responses include `planVersionId`. Existing code-only order requests
still work; version-aware clients send `planVersionId` and refresh on HTTP 409.
All clients must display/accept the amount returned for their actual gateway order.

## Verification

```text
mvn -Dtest=RazorpayVerificationFailurePersistenceTest,MoneyTest,PlanPricingControllerTest test
mvn -Dsubscription.test.jdbc=jdbc:postgresql://127.0.0.1:55439/subscription_test -Dtest=RazorpayVerificationFailurePersistenceTest,SubscriptionMigrationPostgresTest test
mvn verify
git diff --check
```

PostgreSQL tests require a dedicated disposable database and `subscription_test`
test user. They use isolated generated schemas. Never point them at production.
Without `subscription.test.jdbc`, service regressions use H2 and the PostgreSQL-only
migration tests are explicitly skipped. Database triggers/partial indexes are tested
by running the actual V60/V61 scripts; service concurrency also runs with the real
PostgreSQL current-row and gateway-ID unique indexes.

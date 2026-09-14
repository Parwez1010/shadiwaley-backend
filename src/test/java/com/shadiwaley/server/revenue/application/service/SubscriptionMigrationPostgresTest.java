package com.shadiwaley.server.revenue.application.service;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

/** Real PostgreSQL checks. Supply -Dsubscription.test.jdbc pointing at an isolated test database. */
@EnabledIfSystemProperty(named = "subscription.test.jdbc", matches = "jdbc:postgresql:.*")
class SubscriptionMigrationPostgresTest {
    private Connection connection;
    private String schema;
    private final UUID user = UUID.randomUUID();
    private final UUID profile = UUID.randomUUID();

    @BeforeEach
    void legacySchema() throws Exception {
        connection = DriverManager.getConnection(System.getProperty("subscription.test.jdbc"), "subscription_test", "");
        schema = "migration_test_" + UUID.randomUUID().toString().replace("-", "");
        execute("CREATE SCHEMA " + schema);
        execute("SET search_path TO " + schema);
        connection.setAutoCommit(false);
        execute("""
                CREATE TABLE user_account (id UUID PRIMARY KEY);
                CREATE TABLE user_profile (id UUID PRIMARY KEY, user_account_id UUID UNIQUE REFERENCES user_account(id));
                CREATE TABLE employee_account (id UUID PRIMARY KEY);
                CREATE TABLE subscription (id UUID PRIMARY KEY, user_account_id UUID, plan_id UUID,
                    plan_code_snapshot VARCHAR(80), amount_paid NUMERIC(12,2), currency VARCHAR(10));
                """);
        execute("INSERT INTO user_account VALUES ('" + user + "'); INSERT INTO user_profile VALUES ('" + profile + "','" + user + "')");
        migrate("V34__revenue_manual_foundation.sql");
        migrate("V54__seed_default_revenue_plans.sql");
        migrate("V57__consolidate_revenue_plans.sql");
        // Reproduce the observed schema: V58's IF NOT EXISTS cannot fix an
        // already-present nullable billing_type column. All six retired rows
        // consequently retain NULL; V58 explicitly initializes the active offers.
        execute("ALTER TABLE revenue_plan ADD COLUMN billing_type VARCHAR(20)");
        migrate("V58__update_revenue_plans.sql");
        connection.commit();
    }

    @AfterEach
    void cleanup() throws Exception {
        if (connection != null) {
            connection.rollback();
            connection.setAutoCommit(true);
            if (schema != null && schema.matches("migration_test_[a-f0-9]{32}")) execute("DROP SCHEMA " + schema + " CASCADE");
            connection.close();
        }
    }

    @Test
    void freeBackfillAndDatabaseConstraintsAreEnforced() throws Exception {
        migrateV60();
        migrate("V61__subscription_entitlement_invariants.sql");
        connection.commit();
        assertThat(scalar("SELECT count(*) FROM family_subscription WHERE current_subscription AND subscription_status='ACTIVE' AND payment_status='NOT_REQUIRED'"))
                .isEqualTo("1");
        assertThat(scalar("SELECT count(*) FROM payment_transaction")).isEqualTo("0");
        rejected("UPDATE revenue_plan_version SET amount=1", "immutable");
        rejected("DELETE FROM revenue_plan_version", "immutable");
        rejected("UPDATE family_subscription SET amount=1", "immutable");
        rejected("UPDATE family_subscription SET subscription_status='PAYMENT_PENDING'", "ck_current_active");
        rejected("""
                INSERT INTO family_subscription (user_account_id,user_profile_id,plan_id,plan_version_id,plan_code,plan_name,
                amount,currency,subscription_status,payment_status,start_at,current_subscription)
                SELECT user_account_id,user_profile_id,plan_id,plan_version_id,plan_code,plan_name,amount,currency,
                'ACTIVE','NOT_REQUIRED',now(),true FROM family_subscription
                """, "uq_family_subscription_current_user");
        rejected("""
                UPDATE revenue_plan SET current_version_id=(SELECT current_version_id FROM revenue_plan WHERE code='SIX_MONTH_999')
                WHERE code='FREE_ONBOARDING'
                """, "fk_current_plan_version");
    }

    @Test
    void ambiguousPaidTermsStopMigrationAndReportIdWithoutChangingAccess() throws Exception {
        migrateV60();
        UUID purchase = legacyPaid(false, "ACTIVE", "PENDING", true);
        connection.commit();
        assertThatThrownBy(() -> migrate("V61__subscription_entitlement_invariants.sql"))
                .hasMessageContaining("paid_purchase_terms_not_attested").hasMessageContaining(purchase.toString());
        connection.rollback();
        assertThat(scalar("SELECT subscription_status FROM family_subscription WHERE id='" + purchase + "'")).isEqualTo("ACTIVE");
        assertThat(scalar("SELECT current_subscription FROM family_subscription WHERE id='" + purchase + "'")).isEqualTo("t");
        assertThat(scalar("SELECT count(*) FROM pg_indexes WHERE schemaname=current_schema() AND indexname='uq_family_subscription_current_user'"))
                .isEqualTo("0");
    }

    @Test
    void explicitlyAttestedPendingPurchaseIsRepairedWithoutGrantingAccess() throws Exception {
        migrateV60();
        UUID purchase = legacyPaid(true, "ACTIVE", "PENDING", true);
        connection.commit();
        migrate("V61__subscription_entitlement_invariants.sql");
        connection.commit();
        assertThat(scalar("SELECT subscription_status FROM family_subscription WHERE id='" + purchase + "'")).isEqualTo("PAYMENT_PENDING");
        assertThat(scalar("SELECT current_subscription FROM family_subscription WHERE id='" + purchase + "'")).isEqualTo("f");
        assertThat(scalar("SELECT checkout_revision FROM family_subscription WHERE id='" + purchase + "'")).isEqualTo("-1");
        assertThat(scalar("SELECT plan_code FROM family_subscription WHERE current_subscription")).isEqualTo("FREE_ONBOARDING");
    }

    @Test
    void duplicateCurrentRowsFailInsteadOfChoosingWinner() throws Exception {
        migrateV60();
        UUID first = legacyPaid(true, "PAYMENT_PENDING", "PENDING", true);
        legacyPaid(true, "PAYMENT_PENDING", "PENDING", true);
        connection.commit();
        assertThatThrownBy(() -> migrate("V61__subscription_entitlement_invariants.sql"))
                .hasMessageContaining("duplicate_current_account").hasMessageContaining(user.toString());
        connection.rollback();
        assertThat(scalar("SELECT count(*) FROM family_subscription WHERE current_subscription")).isEqualTo("2");
    }

    @Test
    void verifiedAttestedPurchaseKeepsItsOriginalDatesAndSnapshots() throws Exception {
        migrateV60();
        UUID purchase = legacyPaid(true, "ACTIVE", "PAID", true);
        execute("UPDATE family_subscription SET start_at='2026-01-01Z', end_at='2099-01-01Z' WHERE id='" + purchase + "'");
        payment(purchase, "PAID", "known_order", "known_payment");
        connection.commit();
        migrate("V61__subscription_entitlement_invariants.sql");
        connection.commit();
        assertThat(scalar("SELECT amount FROM family_subscription WHERE id='" + purchase + "'")).isEqualTo("999.00");
        assertThat(scalar("SELECT extract(year from start_at) FROM family_subscription WHERE id='" + purchase + "'")).isEqualTo("2026");
        assertThat(scalar("SELECT current_subscription FROM family_subscription WHERE id='" + purchase + "'")).isEqualTo("t");
        rejected("UPDATE payment_transaction SET amount=1", "immutable");
        UUID second = legacyPaid(true, "PAYMENT_PENDING", "PENDING", false);
        connection.commit();
        assertThatThrownBy(() -> payment(second, "PENDING", "known_order", null)).hasMessageContaining("uq_payment_gateway_order");
        connection.rollback();
        assertThatThrownBy(() -> payment(second, "PENDING", "different_order", "known_payment")).hasMessageContaining("uq_payment_gateway_payment");
        connection.rollback();
    }

    @Test
    void actualSixInactiveLegacyRowsRemainUnchangedAndOnlyActivePlansAreVersioned() throws Exception {
        assertThat(scalar("""
                SELECT string_agg(code || ':' || price || ':' || duration_days, ',' ORDER BY code)
                FROM revenue_plan WHERE active=false AND billing_type IS NULL
                """)).isEqualTo("BASIC:999.00:30,BASIC_299:299.00:30,ELITE:7999.00:180,ELITE_2499:2499.00:0,PREMIUM:2999.00:90,PREMIUM_999:999.00:30");
        String before = scalar("SELECT jsonb_agg(to_jsonb(p) ORDER BY code)::text FROM revenue_plan p WHERE active=false");
        migrateV60();
        assertThat(scalar("SELECT jsonb_agg(to_jsonb(p) - 'current_version_id' ORDER BY code)::text FROM revenue_plan p WHERE active=false"))
                .isEqualTo(before);
        assertThat(scalar("SELECT count(*) FROM revenue_plan WHERE active=false AND current_version_id IS NULL")).isEqualTo("6");
        assertThat(scalar("SELECT count(*) FROM revenue_plan_version")).isEqualTo("3");
        assertThat(scalar("SELECT count(*) FROM revenue_plan p JOIN revenue_plan_version v ON v.id=p.current_version_id AND v.plan_id=p.id WHERE p.active"))
                .isEqualTo("3");
        migrate("V61__subscription_entitlement_invariants.sql");
        connection.commit();
        assertThat(scalar("SELECT jsonb_agg(to_jsonb(p) - 'current_version_id' ORDER BY code)::text FROM revenue_plan p WHERE active=false"))
                .isEqualTo(before);
    }

    @Test
    void inactiveLegacyPurchaseKeepsItsHistoryAndV61RequiresExplicitTerms() throws Exception {
        UUID purchase = UUID.randomUUID();
        // A real pre-V60 purchase cannot have a plan_version_id yet.
        execute("INSERT INTO family_subscription(id,user_account_id,user_profile_id,plan_id,plan_code,plan_name,amount,currency,subscription_status,payment_status,current_subscription,start_at) "
                + "SELECT '" + purchase + "','" + user + "','" + profile + "',id,code,name,price,currency,'ACTIVE','PAID',true,'2026-01-01Z' FROM revenue_plan WHERE code='ELITE_2499'");
        payment(purchase, "PAID", "legacy_order", "legacy_payment");
        String before = scalar("SELECT to_jsonb(s)::text FROM family_subscription s WHERE id='" + purchase + "'");
        String paymentBefore = scalar("SELECT to_jsonb(p)::text FROM payment_transaction p WHERE subscription_id='" + purchase + "'");
        connection.commit();
        migrateV60();
        assertThat(scalar("SELECT plan_version_id FROM family_subscription WHERE id='" + purchase + "'")).isNull();
        assertThatThrownBy(() -> migrate("V61__subscription_entitlement_invariants.sql"))
                .hasMessageContaining("paid_purchase_terms_not_attested:" + purchase);
        connection.rollback();
        assertThat(scalar("SELECT (to_jsonb(s) - 'plan_version_id' - 'checkout_revision')::text FROM family_subscription s WHERE id='" + purchase + "'"))
                .isEqualTo(before);
        assertThat(scalar("SELECT to_jsonb(p)::text FROM payment_transaction p WHERE subscription_id='" + purchase + "'"))
                .isEqualTo(paymentBefore);
        assertThat(scalar("SELECT count(*) FROM revenue_plan_version v JOIN revenue_plan p ON p.id=v.plan_id WHERE p.active=false"))
                .isEqualTo("0");
    }

    @Test
    void otherNullableInactiveEntitlementFieldsAreNotInventedEither() throws Exception {
        for (String field : new String[]{"rishta_requests_per_month", "profiles_per_week", "browse_profiles", "family_chat",
                "autopilot_dispatch", "dedicated_crm", "meeting_coordination", "priority_profile_review"}) {
            execute("ALTER TABLE revenue_plan ALTER COLUMN " + field + " DROP NOT NULL");
            execute("UPDATE revenue_plan SET " + field + "=NULL WHERE active=false");
        }
        String before = scalar("SELECT jsonb_agg(to_jsonb(p) ORDER BY code)::text FROM revenue_plan p WHERE active=false");
        connection.commit();
        migrateV60();
        assertThat(scalar("SELECT jsonb_agg(to_jsonb(p) - 'current_version_id' ORDER BY code)::text FROM revenue_plan p WHERE active=false"))
                .isEqualTo(before);
        migrate("V61__subscription_entitlement_invariants.sql");
        connection.commit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"active", "code", "name", "price", "currency", "billing_type", "rishta_requests_per_month",
            "profiles_per_week", "browse_profiles", "family_chat", "autopilot_dispatch", "dedicated_crm",
            "meeting_coordination", "priority_profile_review"})
    void missingRequiredActiveFieldFailsWithPlanIdAndFieldInsteadOfDefaulting(String field) throws Exception {
        String planId = scalar("SELECT id FROM revenue_plan WHERE code='SIX_MONTH_999'");
        execute("ALTER TABLE revenue_plan ALTER COLUMN " + field + " DROP NOT NULL");
        execute("UPDATE revenue_plan SET " + field + "=NULL WHERE id='" + planId + "'");
        connection.commit();
        assertThatThrownBy(() -> migrate("V60__immutable_plan_versions.sql"))
                .hasMessageContaining("V60 active catalog requires explicit reconciliation")
                .hasMessageContaining(planId).hasMessageContaining(field);
        connection.rollback();
        assertThat(scalar("SELECT to_regclass(current_schema() || '.revenue_plan_version')")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"duration_days=0", "duration_days=-1", "billing_type='UNKNOWN'", "price=-1",
            "price='NaN'", "currency=''", "rishta_requests_per_month=-2", "profiles_per_week=-2"})
    void invalidActiveValuesAreReportedWithoutNormalization(String assignment) throws Exception {
        execute("UPDATE revenue_plan SET " + assignment + " WHERE code='SIX_MONTH_999'");
        connection.commit();
        assertThatThrownBy(() -> migrate("V60__immutable_plan_versions.sql"))
                .hasMessageContaining("V60 active catalog requires explicit reconciliation")
                .hasMessageContaining("SIX_MONTH_999").hasMessageContaining(assignment.split("=")[0]);
        connection.rollback();
    }

    private void migrateV60() throws Exception {
        migrate("V60__immutable_plan_versions.sql");
        connection.commit();
    }

    private UUID legacyPaid(boolean attested, String status, String payment, boolean current) throws SQLException {
        UUID id = UUID.randomUUID();
        execute("INSERT INTO family_subscription(id,user_account_id,user_profile_id,plan_id,plan_version_id,plan_code,plan_name,amount,currency,subscription_status,payment_status,current_subscription) "
                + "SELECT '" + id + "','" + user + "','" + profile + "',p.id," + (attested ? "p.current_version_id" : "NULL")
                + ",p.code,p.name,999,'INR','" + status + "','" + payment + "'," + current + " FROM revenue_plan p WHERE code='SIX_MONTH_999'");
        return id;
    }

    private void payment(UUID subscription, String status, String order, String payment) throws SQLException {
        try (var ps = connection.prepareStatement("""
                INSERT INTO payment_transaction(subscription_id,user_account_id,user_profile_id,plan_code,plan_name,amount,currency,
                    payment_mode,payment_status,paid_at,gateway_provider,gateway_order_id,gateway_payment_id)
                SELECT id,user_account_id,user_profile_id,plan_code,plan_name,amount,currency,'RAZORPAY',?,now(),'RAZORPAY',?,?
                FROM family_subscription WHERE id=?
                """)) {
            ps.setString(1, status); ps.setString(2, order); ps.setString(3, payment); ps.setObject(4, subscription); ps.executeUpdate();
        }
    }

    private void rejected(String sql, String message) throws SQLException {
        assertThatThrownBy(() -> execute(sql)).hasMessageContaining(message);
        connection.rollback();
    }
    private void migrate(String name) throws Exception {
        try (var stream = getClass().getResourceAsStream("/db/migration/migration/" + name)) {
            execute(new String(java.util.Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8));
        }
    }
    private void execute(String sql) throws SQLException { try (var statement = connection.createStatement()) { statement.execute(sql); } }
    private String scalar(String sql) throws SQLException {
        try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) { result.next(); return result.getString(1); }
    }
}

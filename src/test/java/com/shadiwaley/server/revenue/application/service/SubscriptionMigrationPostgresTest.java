package com.shadiwaley.server.revenue.application.service;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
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
        migrate("V58__update_revenue_plans.sql");
        migrate("V60__immutable_plan_versions.sql");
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

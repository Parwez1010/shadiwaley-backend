package com.shadiwaley.server.common.businessid;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BusinessIdGeneratorService {

    private static BusinessIdGeneratorService INSTANCE;

    private final JdbcTemplate jdbcTemplate;

    @jakarta.annotation.PostConstruct
    public void init() {
        INSTANCE = this;
        log.info("BusinessIdGeneratorService initialized successfully.");
    }

    public static BusinessIdGeneratorService getInstance() {
        return INSTANCE;
    }

    public static String fallbackId(EntityPrefix prefix) {
        long fallbackVal = Math.abs(java.util.concurrent.ThreadLocalRandom.current().nextLong(100000, 999999));
        return String.format("QBL-%s-%06d", prefix.getCode(), fallbackVal);
    }

    public enum EntityPrefix {
        PROFILE("PRF", "seq_qbl_prf"),
        CRM_CASE("CRM", "seq_qbl_crm"),
        PROPOSAL("PRP", "seq_qbl_prp"),
        RISHTA_REQUEST("RIS", "seq_qbl_ris"),
        MATCH_RECOMMENDATION("REC", "seq_qbl_rec"),
        FOLLOW_UP("FUP", "seq_qbl_fup"),
        EMPLOYEE("EMP", "seq_qbl_emp"),
        PAYMENT("PAY", "seq_qbl_pay"),
        SUBSCRIPTION("SUB", "seq_qbl_sub"),
        FAMILY_CONSENT("CNS", "seq_qbl_cns"),
        MUTUAL_INTEREST("MNT", "seq_qbl_mnt"),
        MILESTONE_STATE("MST", "seq_qbl_mst"),
        MEETING("MTG", "seq_qbl_mtg"),
        MILESTONE_EVENT("MEV", "seq_qbl_mev"),
        OUTCOME_CLOSURE("CLS", "seq_qbl_cls");

        private final String code;
        private final String sequenceName;

        EntityPrefix(String code, String sequenceName) {
            this.code = code;
            this.sequenceName = sequenceName;
        }

        public String getCode() {
            return code;
        }

        public String getSequenceName() {
            return sequenceName;
        }
    }

    public String generate(EntityPrefix entityPrefix) {
        String sql = "SELECT nextval('" + entityPrefix.getSequenceName() + "')";
        Long seqVal = jdbcTemplate.queryForObject(sql, Long.class);
        if (seqVal == null) {
            throw new IllegalStateException("Failed to obtain next sequence value for " + entityPrefix.getSequenceName());
        }
        return formatId(entityPrefix.getCode(), seqVal);
    }

    public static String formatId(String code, long seqVal) {
        return String.format("QBL-%s-%06d", code, seqVal);
    }

    public String nextProfileId() {
        return generate(EntityPrefix.PROFILE);
    }

    public String nextCrmCaseId() {
        return generate(EntityPrefix.CRM_CASE);
    }

    public String nextProposalId() {
        return generate(EntityPrefix.PROPOSAL);
    }

    public String nextRishtaRequestId() {
        return generate(EntityPrefix.RISHTA_REQUEST);
    }

    public String nextRecommendationId() {
        return generate(EntityPrefix.MATCH_RECOMMENDATION);
    }

    public String nextFamilyConsentId() {
        return generate(EntityPrefix.FAMILY_CONSENT);
    }

    public String nextMutualInterestId() {
        return generate(EntityPrefix.MUTUAL_INTEREST);
    }

    public String nextFollowUpId() {
        return generate(EntityPrefix.FOLLOW_UP);
    }

    public String nextEmployeeId() {
        return generate(EntityPrefix.EMPLOYEE);
    }

    public String nextPaymentId() {
        return generate(EntityPrefix.PAYMENT);
    }

    public String nextSubscriptionId() {
        return generate(EntityPrefix.SUBSCRIPTION);
    }
}

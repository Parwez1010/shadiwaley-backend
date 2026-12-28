package com.shadiwaley.server.rishtapipeline.application.service;

import com.shadiwaley.server.crm.domain.CrmCaseStage;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import com.shadiwaley.server.milestone.infrastructure.repository.RelationshipMilestoneStateRepository;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.entity.ProposalStatusHistory;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalStatusHistoryRepository;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.rishtapipeline.dto.response.RishtaReconciliationReportResponse;
import com.shadiwaley.server.rishtapipeline.dto.response.RishtaReconciliationReportResponse.ReconciliationFinding;
import com.shadiwaley.server.rishtapipeline.infrastructure.repository.ProposalLifecyclePhaseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RishtaReconciliationService {

    private final ProposalRepository proposalRepository;
    private final ProposalStatusHistoryRepository proposalStatusHistoryRepository;
    private final RishtaRequestRepository rishtaRequestRepository;
    private final CrmCaseRepository crmCaseRepository;
    private ProposalLifecyclePhaseRepository proposalLifecyclePhaseRepository;
    private RelationshipMilestoneStateRepository milestoneStateRepository;

    @Autowired(required = false)
    public void setProposalLifecyclePhaseRepository(ProposalLifecyclePhaseRepository proposalLifecyclePhaseRepository) {
        this.proposalLifecyclePhaseRepository = proposalLifecyclePhaseRepository;
    }

    @Autowired(required = false)
    public void setMilestoneStateRepository(RelationshipMilestoneStateRepository milestoneStateRepository) {
        this.milestoneStateRepository = milestoneStateRepository;
    }

    @Transactional(readOnly = true)
    public Map<UUID, List<String>> findProposalReconciliationIssuesMap() {
        RishtaReconciliationReportResponse report = generateDryRunReport();
        Map<UUID, LinkedHashSet<String>> map = new LinkedHashMap<>();
        if (report.getIssues() != null) {
            for (ReconciliationFinding finding : report.getIssues()) {
                if ("PROPOSAL".equals(finding.getEntityType()) && finding.getEntityId() != null) {
                    map.computeIfAbsent(finding.getEntityId(), k -> new LinkedHashSet<>())
                            .add(finding.getCategory());
                }
            }
        }
        // Include duplicate active-pair findings and duplicate ACCEPTED profile conflicts across both involved proposals
        List<Proposal> proposals = proposalRepository.findAll();
        Map<String, List<Proposal>> activeByPair = new HashMap<>();
        Map<UUID, List<Proposal>> acceptedByProfile = new HashMap<>();
        Map<UUID, RelationshipMilestoneState> milestoneByProposal = milestoneStateRepository != null
                ? milestoneStateRepository.findAll().stream()
                .collect(Collectors.toMap(m -> m.getProposal().getId(), m -> m, (a, b) -> a))
                : Map.of();

        for (Proposal p : proposals) {
            if (p.getFromProfile() != null && p.getToProfile() != null
                    && ProposalTransitionPolicy.ACTIVE_STATUSES.contains(p.getStatus())) {
                String pairKey = canonicalPairKey(p.getFromProfile().getId(), p.getToProfile().getId());
                activeByPair.computeIfAbsent(pairKey, k -> new ArrayList<>()).add(p);
            }
            if (p.getStatus() == ProposalStatus.ACCEPTED) {
                RelationshipMilestoneState rms = milestoneByProposal.get(p.getId());
                if (rms == null || (rms.getRelationshipOutcome() != RelationshipOutcome.BROKEN_CANCELLED
                        && rms.getRelationshipOutcome() != RelationshipOutcome.WITHDRAWN_OR_CLOSED)) {
                    if (p.getFromProfile() != null) {
                        acceptedByProfile.computeIfAbsent(p.getFromProfile().getId(), k -> new ArrayList<>()).add(p);
                    }
                    if (p.getToProfile() != null) {
                        acceptedByProfile.computeIfAbsent(p.getToProfile().getId(), k -> new ArrayList<>()).add(p);
                    }
                }
            }
        }
        for (List<Proposal> dupPair : activeByPair.values()) {
            if (dupPair.size() > 1) {
                for (Proposal p : dupPair) {
                    map.computeIfAbsent(p.getId(), k -> new LinkedHashSet<>()).add("DUPLICATE_ACTIVE_PROPOSAL_PAIR");
                }
            }
        }
        for (List<Proposal> conflicts : acceptedByProfile.values()) {
            if (conflicts.size() > 1) {
                for (Proposal p : conflicts) {
                    map.computeIfAbsent(p.getId(), k -> new LinkedHashSet<>()).add("DUPLICATE_ACCEPTED_PROFILE");
                }
            }
        }

        Map<UUID, List<String>> out = new LinkedHashMap<>();
        map.forEach((k, v) -> out.put(k, List.copyOf(v)));
        return out;
    }

    @Transactional(readOnly = true)
    public RishtaReconciliationReportResponse generateDryRunReport() {
        List<Proposal> proposals = proposalRepository.findAll();
        List<RishtaRequest> rishtaRequests = rishtaRequestRepository.findAll();
        List<CrmCase> crmCases = crmCaseRepository.findAll();
        List<ProposalStatusHistory> allHistories = proposalStatusHistoryRepository.findAll();

        Map<UUID, List<ProposalStatusHistory>> historiesByProposal = allHistories.stream()
                .filter(h -> h.getProposal() != null)
                .collect(Collectors.groupingBy(h -> h.getProposal().getId()));

        List<ReconciliationFinding> findings = new ArrayList<>();

        // 1. Check Proposals: CrmCase sync, actor attribution, status history, duplicates
        Map<String, List<Proposal>> activeProposalsByPair = new HashMap<>();
        Set<UUID> linkedRishtaIds = new HashSet<>();

        for (Proposal p : proposals) {
            if (p.getRishtaRequest() != null) {
                linkedRishtaIds.add(p.getRishtaRequest().getId());
            }

            if (ProposalTransitionPolicy.ACTIVE_STATUSES.contains(p.getStatus())) {
                String pairKey = canonicalPairKey(p.getFromProfile().getId(), p.getToProfile().getId());
                activeProposalsByPair.computeIfAbsent(pairKey, k -> new ArrayList<>()).add(p);
            }

            CrmCase crmCase = p.getCrmCase();
            if (crmCase != null) {
                if (p.getStatus() == ProposalStatus.ACCEPTED
                        && (crmCase.getStatus() == CrmCaseStatus.CLOSED || crmCase.getStage() == CrmCaseStage.CLOSED_SUCCESS)) {
                    findings.add(ReconciliationFinding.builder()
                            .category("ACCEPTED_PROPOSAL_PREMATURE_CRM_CLOSURE")
                            .severity("HIGH")
                            .entityType("PROPOSAL")
                            .entityId(p.getId())
                            .businessId(p.getBusinessId())
                            .relatedBusinessId(crmCase.getBusinessId())
                            .expectedInvariant("Accepted proposal must keep CRM case operational (IN_PROGRESS / FAMILY_INTERESTED) until marriage closure")
                            .observedState("Proposal=" + p.getStatus() + ", CrmCase=" + crmCase.getStatus() + "/" + crmCase.getStage())
                            .proposedRemediation("Reopen " + crmCase.getBusinessId() + " to IN_PROGRESS / FAMILY_INTERESTED upon explicit review")
                            .build());
                } else if (p.getStatus() == ProposalStatus.ACCEPTED
                        && crmCase.getStatus() == CrmCaseStatus.IN_PROGRESS
                        && crmCase.getStage() == CrmCaseStage.MATCH_SUGGESTED) {
                    findings.add(ReconciliationFinding.builder()
                            .category("PROPOSAL_CRM_CASE_STAGE_DRIFT")
                            .severity("MEDIUM")
                            .entityType("PROPOSAL")
                            .entityId(p.getId())
                            .businessId(p.getBusinessId())
                            .relatedBusinessId(crmCase.getBusinessId())
                            .expectedInvariant("Accepted proposal should sync active CrmCase stage beyond MATCH_SUGGESTED")
                            .observedState("Proposal=" + p.getStatus() + ", CrmCase=" + crmCase.getStatus() + "/" + crmCase.getStage())
                            .proposedRemediation("Sync " + crmCase.getBusinessId() + " stage to FAMILY_INTERESTED upon explicit review")
                            .build());
                }
            } else {
                findings.add(ReconciliationFinding.builder()
                        .category("PROPOSAL_WITHOUT_CRM_CASE")
                        .severity("INFO")
                        .entityType("PROPOSAL")
                        .entityId(p.getId())
                        .businessId(p.getBusinessId())
                        .relatedBusinessId(null)
                        .expectedInvariant("Formal proposal is discoverable in Admin unassigned queue; assign CRM case only via ops workflow")
                        .observedState("Proposal status=" + p.getStatus() + ", crm_case_id=NULL")
                        .proposedRemediation("Review in Admin unassigned queue and assign CRM owner if assisted coordination is needed")
                        .build());
            }

            // Missing actor attribution
            boolean hasLastUpdater = p.getLastUpdatedByEmployee() != null
                    || p.getLastUpdatedByUser() != null
                    || (p.getLastUpdatedByActorType() != null && p.getLastUpdatedByName() != null);
            if (!hasLastUpdater) {
                findings.add(ReconciliationFinding.builder()
                        .category("MISSING_ACTOR_ATTRIBUTION")
                        .severity("MEDIUM")
                        .entityType("PROPOSAL")
                        .entityId(p.getId())
                        .businessId(p.getBusinessId())
                        .relatedBusinessId(crmCase != null ? crmCase.getBusinessId() : null)
                        .expectedInvariant("Proposal must record acting employee, customer user, or system actor attribution")
                        .observedState("status=" + p.getStatus() + ", lastUpdatedByEmployee=NULL, lastUpdatedByActorType=" + p.getLastUpdatedByActorType())
                        .proposedRemediation("Backfill actor attribution from proposal_status_history / dispatched_by_employee upon approval")
                        .build());
            }

            // Missing / mismatched status history
            List<ProposalStatusHistory> histories = historiesByProposal.getOrDefault(p.getId(), List.of());
            if (histories.isEmpty()) {
                findings.add(ReconciliationFinding.builder()
                        .category("MISSING_STATUS_HISTORY")
                        .severity("HIGH")
                        .entityType("PROPOSAL")
                        .entityId(p.getId())
                        .businessId(p.getBusinessId())
                        .relatedBusinessId(null)
                        .expectedInvariant("Every Proposal must have at least one proposal_status_history entry")
                        .observedState("0 status history rows; current status=" + p.getStatus())
                        .proposedRemediation("Append reconciled baseline history row referencing creation/update timestamps")
                        .build());
            } else {
                ProposalStatusHistory latest = histories.stream()
                        .max(Comparator.comparing(ProposalStatusHistory::getCreatedAt))
                        .orElse(null);
                if (latest != null && latest.getStatus() != p.getStatus()) {
                    findings.add(ReconciliationFinding.builder()
                            .category("STATUS_HISTORY_DRIFT")
                            .severity("HIGH")
                            .entityType("PROPOSAL")
                            .entityId(p.getId())
                            .businessId(p.getBusinessId())
                            .relatedBusinessId(null)
                            .expectedInvariant("Latest proposal_status_history entry must match current proposal.status")
                            .observedState("proposal.status=" + p.getStatus() + ", latestHistory=" + latest.getStatus())
                            .proposedRemediation("Inspect audit log and append reconciliation history entry upon approval")
                            .build());
                }
            }
        }

        // 2. Duplicate active proposal pairs
        for (Map.Entry<String, List<Proposal>> entry : activeProposalsByPair.entrySet()) {
            if (entry.getValue().size() > 1) {
                String ids = entry.getValue().stream()
                        .map(p -> p.getBusinessId() + "(" + p.getStatus() + ")")
                        .collect(Collectors.joining(", "));
                Proposal first = entry.getValue().get(0);
                findings.add(ReconciliationFinding.builder()
                        .category("DUPLICATE_ACTIVE_PROPOSAL_PAIR")
                        .severity("HIGH")
                        .entityType("PROPOSAL_PAIR")
                        .entityId(first.getId())
                        .businessId(first.getBusinessId())
                        .relatedBusinessId(ids)
                        .expectedInvariant("At most 1 active proposal may exist for any unordered profile pair")
                        .observedState(entry.getValue().size() + " active proposals: " + ids)
                        .proposedRemediation("Cancel superseded duplicate proposals and keep canonical active record")
                        .build());
            }
        }

        // 3. Premature CLOSED_SUCCESS cases without linked ACCEPTED/married rule check
        for (CrmCase c : crmCases) {
            if (c.getStage() == CrmCaseStage.CLOSED_SUCCESS) {
                findings.add(ReconciliationFinding.builder()
                        .category("PREMATURE_CLOSED_SUCCESS_CASE")
                        .severity("HIGH")
                        .entityType("CRM_CASE")
                        .entityId(c.getId())
                        .businessId(c.getBusinessId())
                        .relatedBusinessId(c.getUserProfile() != null ? c.getUserProfile().getDisplayId() : null)
                        .expectedInvariant("CLOSED_SUCCESS requires confirmed marriage completion (Release 2+); verify closure was not triggered by Proposal ACCEPTED")
                        .observedState("status=" + c.getStatus() + ", stage=" + c.getStage() + ", outcome=" + c.getLastOutcome())
                        .proposedRemediation("Verify whether family marriage actually completed; otherwise reopen to IN_PROGRESS")
                        .build());
            }
        }

        // 4. RishtaRequest <-> Proposal missing links
        for (RishtaRequest rr : rishtaRequests) {
            boolean linked = linkedRishtaIds.contains(rr.getId());
            if (rr.getStatus() == RishtaRequestStatus.ACCEPTED && !linked) {
                findings.add(ReconciliationFinding.builder()
                        .category("ACCEPTED_RISHTA_MISSING_PROPOSAL")
                        .severity("HIGH")
                        .entityType("RISHTA_REQUEST")
                        .entityId(rr.getId())
                        .businessId(rr.getBusinessId())
                        .relatedBusinessId(rr.getSenderProfile().getDisplayId() + " -> " + rr.getReceiverProfile().getDisplayId())
                        .expectedInvariant("Every mutually ACCEPTED RishtaRequest must map to a canonical Proposal in Rishta Pipeline")
                        .observedState("RishtaRequest status=ACCEPTED with no linked Proposal")
                        .proposedRemediation("Link existing pair Proposal or create canonical CUSTOMER_RISHTA Proposal")
                        .build());
            } else if (!linked) {
                // Check if an unlinked Proposal exists for same unordered pair
                String key = canonicalPairKey(rr.getSenderProfile().getId(), rr.getReceiverProfile().getId());
                List<Proposal> matchingProposals = activeProposalsByPair.getOrDefault(key, List.of());
                if (!matchingProposals.isEmpty()) {
                    findings.add(ReconciliationFinding.builder()
                            .category("MISSING_PROPOSAL_RISHTA_LINK")
                            .severity("MEDIUM")
                            .entityType("RISHTA_REQUEST")
                            .entityId(rr.getId())
                            .businessId(rr.getBusinessId())
                            .relatedBusinessId(matchingProposals.get(0).getBusinessId())
                            .expectedInvariant("Co-existing RishtaRequest and active Proposal for the same pair should reference each other")
                            .observedState("RishtaRequest=" + rr.getStatus() + ", active Proposal=" + matchingProposals.get(0).getBusinessId() + " (" + matchingProposals.get(0).getStatus() + ")")
                            .proposedRemediation("Set proposal.rishta_request_id = " + rr.getId() + " and align statuses upon explicit review")
                            .build());
                }
            }
        }

        // 5. Verify every proposal maps to exactly ONE authoritative lifecycle phase
        if (proposalLifecyclePhaseRepository != null) {
            List<UUID> invalidPhaseProposals = proposalLifecyclePhaseRepository.findProposalIdsWithInvalidLifecyclePhaseMapping();
            for (UUID badProposalId : invalidPhaseProposals) {
                Proposal bad = proposals.stream().filter(p -> p.getId().equals(badProposalId)).findFirst().orElse(null);
                findings.add(ReconciliationFinding.builder()
                        .category("PROPOSAL_LIFECYCLE_PHASE_MAPPING_ERROR")
                        .severity("HIGH")
                        .entityType("PROPOSAL")
                        .entityId(badProposalId)
                        .businessId(bad != null ? bad.getBusinessId() : null)
                        .relatedBusinessId(null)
                        .expectedInvariant("Every proposal must map to exactly one lifecycle phase (ACTIVE, CONFIRMED, CLOSED)")
                        .observedState(bad != null ? "status=" + bad.getStatus() : "Missing or duplicate proposal_lifecycle_phase row")
                        .proposedRemediation("Verify proposal_lifecycle_phase view and relationship_milestone_state uniqueness")
                        .build());
            }
        }

        Map<String, Long> byCategory = findings.stream()
                .collect(Collectors.groupingBy(ReconciliationFinding::getCategory, LinkedHashMap::new, Collectors.counting()));

        return RishtaReconciliationReportResponse.builder()
                .generatedAt(Instant.now())
                .readOnlyDryRun(true)
                .totalProposalsScanned(proposals.size())
                .totalRishtaRequestsScanned(rishtaRequests.size())
                .totalCrmCasesScanned(crmCases.size())
                .totalIssues(findings.size())
                .issuesByCategory(byCategory)
                .issues(findings)
                .build();
    }

    private String canonicalPairKey(UUID p1, UUID p2) {
        return p1.compareTo(p2) <= 0 ? p1 + ":" + p2 : p2 + ":" + p1;
    }
}

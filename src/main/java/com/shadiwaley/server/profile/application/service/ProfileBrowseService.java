package com.shadiwaley.server.profile.application.service;

import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import com.shadiwaley.server.availability.infrastructure.specification.ProfileAvailabilitySpecifications;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import com.shadiwaley.server.customer.proposal.application.service.CustomerProposalService;
import com.shadiwaley.server.customer.savedprofile.infrastructure.repository.SavedProfileRepository;
import com.shadiwaley.server.matchmaking.application.service.MatchScoreService;
import com.shadiwaley.server.media.application.service.MediaService;
import com.shadiwaley.server.media.domain.MediaReviewStatus;
import com.shadiwaley.server.media.domain.MediaType;
import com.shadiwaley.server.media.domain.MediaVisibility;
import com.shadiwaley.server.media.domain.WhatsappConsent;
import com.shadiwaley.server.media.dto.AuthorizedPhotoResponse;
import com.shadiwaley.server.media.infrastructure.entity.MediaFile;
import com.shadiwaley.server.media.infrastructure.repository.MediaFileRepository;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.mutualinterest.dto.CustomerMutualInterestResponse;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.mutualinterest.infrastructure.repository.MatchInterestPairRepository;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.preferences.infrastructure.entity.UserPreferences;
import com.shadiwaley.server.preferences.infrastructure.repository.UserPreferencesRepository;
import com.shadiwaley.server.profile.domain.ProfileStatus;
import com.shadiwaley.server.profile.dto.request.BrowseProfileFilterRequest;
import com.shadiwaley.server.profile.dto.response.BrowseProfilesResponse;
import com.shadiwaley.server.profile.dto.response.MatchBreakdownResponse;
import com.shadiwaley.server.profile.dto.response.ProfileCardResponse;
import com.shadiwaley.server.profile.dto.response.ProfileDetailResponse;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.safety.application.service.UserSafetyService;
import com.shadiwaley.server.safety.infrastructure.entity.UserBlock;
import com.shadiwaley.server.security.AuthUser;
import com.shadiwaley.server.subscription.application.service.SubscriptionService;
import com.shadiwaley.server.subscription.domain.SubscriptionFeature;
import com.shadiwaley.server.user.domain.UserSide;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProfileBrowseService {

    private final UserAccountRepository userAccountRepository;
    private final UserProfileRepository userProfileRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final MediaFileRepository mediaFileRepository;
    private final MatchScoreService matchScoreService;
    private final SubscriptionService subscriptionService;

    private final RishtaRequestRepository rishtaRequestRepository;
    private final ProposalRepository proposalRepository;
    private final SavedProfileRepository savedProfileRepository;
    private final UserSafetyService userSafetyService;
    private final MatchInterestPairRepository matchInterestPairRepository;
    private final MutualInterestService mutualInterestService;
    private final MediaService mediaService;
    private ProfileAvailabilityService profileAvailabilityService;

    @Autowired(required = false)
    public void setProfileAvailabilityService(@Lazy ProfileAvailabilityService profileAvailabilityService) {
        this.profileAvailabilityService = profileAvailabilityService;
    }

    private record RelationshipInfo(
            String proposalStatus,
            String relationshipStatus,
            String relationshipStageLabel,
            UUID activeProposalId,
            UUID activeRishtaRequestId
    ) {
    }

    @Transactional(readOnly = true)
    public BrowseProfilesResponse browse(BrowseProfileFilterRequest filter) {
        UUID viewerUserId = AuthUser.getCurrentUserId();

        UserAccount viewerAccount = getViewerAccount(viewerUserId);
        UserProfile viewerProfile = getViewerProfile(viewerUserId);
        ParentProfile viewerParent = getViewerParent(viewerUserId);
        UserPreferences viewerPreferences = getViewerPreferences(viewerProfile.getId());

        Map<UUID, RelationshipInfo> relationshipMap =
                getRelationshipMap(viewerUserId);

        Set<UUID> savedProfileIds =
                getSavedProfileIds(viewerUserId);


        int page = filter.getPage() == null ? 0 : Math.max(filter.getPage(), 0);
        int size = filter.getSize() == null ? 10 : Math.min(Math.max(filter.getSize(), 1), 50);

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Page<UserProfile> result = userProfileRepository.findAll(
                browseSpecification(viewerUserId, oppositeSide(viewerAccount.getSide()), filter),
                pageable
        );

        Map<String, MatchInterestPair> pairMap = loadPairMap(viewerProfile.getId(), result.getContent());

        return BrowseProfilesResponse.builder()
                .profiles(result.getContent()
                        .stream()
                        .map(candidate -> toCard(
                                viewerProfile,
                                viewerParent,
                                viewerPreferences,
                                candidate,
                                relationshipMap,
                                savedProfileIds,
                                pairMap.get(CanonicalPairKey.pairKey(viewerProfile.getId(), candidate.getId()))
                        )).toList())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Transactional
    public ProfileDetailResponse getProfileDetail(UUID profileId) {
        UUID viewerUserId = AuthUser.getCurrentUserId();

        UserAccount viewerAccount = getViewerAccount(viewerUserId);
        UserProfile viewerProfile = getViewerProfile(viewerUserId);
        ParentProfile viewerParent = getViewerParent(viewerUserId);
        UserPreferences viewerPreferences = getViewerPreferences(viewerProfile.getId());

        UserProfile candidate = userProfileRepository.findById(profileId)
                .orElseThrow(() -> new EntityNotFoundException("Profile not found"));

        if (candidate.getProfileStatus() != ProfileStatus.LIVE) {
            throw new IllegalArgumentException("This profile is not available for browsing");
        }

        if (candidate.getUserAccount().getId().equals(viewerUserId)) {
            throw new IllegalArgumentException("You cannot view your own profile in browse");
        }

        if (candidate.getUserAccount().getSide() != oppositeSide(viewerAccount.getSide())) {
            throw new IllegalArgumentException("This profile is not available for your account type");
        }

        if (userSafetyService.isBlockedBetween(viewerUserId, candidate.getUserAccount().getId())) {
            throw new LifecycleConflictException("RELATIONSHIP_BLOCKED", "This profile is unavailable due to a safety block");
        }

        RelationshipInfo rel = getRelationshipMap(viewerUserId).get(candidate.getId());
        if (profileAvailabilityService != null
                && !profileAvailabilityService.isProfileAvailable(candidate.getId())
                && (rel == null || !"ACCEPTED".equalsIgnoreCase(rel.proposalStatus()))) {
            throw new LifecycleConflictException(
                    "PROFILE_UNAVAILABLE",
                    "This profile is currently not available for matchmaking."
            );
        }
        CustomerMutualInterestResponse mutualInterest = mutualInterestService.getCustomerPairSummary(candidate.getId());
        boolean hasExistingRelationship = rel != null
                || (mutualInterest != null && mutualInterest.getPairId() != null);
        if (!hasExistingRelationship) {
            subscriptionService.validateFeatureAccess(
                    viewerUserId,
                    SubscriptionFeature.PROFILE_VIEW
            );
        }

        ParentProfile candidateParent = getViewerParent(candidate.getUserAccount().getId());

        MatchBreakdownResponse match = matchScoreService.calculate(
                viewerProfile,
                viewerParent,
                viewerPreferences,
                candidate,
                candidateParent
        );

        if (!hasExistingRelationship) {
            subscriptionService.incrementProfileViewUsage(viewerUserId);
        }

        boolean saved = getSavedProfileIds(viewerUserId).contains(candidate.getId());
        List<AuthorizedPhotoResponse> authorizedPhotos = mediaService.getAuthorizedCandidatePhotos(viewerUserId, candidate.getId());

        return ProfileDetailResponse.builder()
                .profileId(candidate.getId())
                .displayId(candidate.getDisplayId())
                .side(candidate.getUserAccount().getSide())
                .firstName(candidate.getCandidateFirstName())
                .candidateAge(candidate.getCandidateAge())
                .candidateHeightCm(candidate.getCandidateHeightCm())
                .district(candidateParent.getDistrict())
                .state(candidateParent.getState())
                .maslak(candidateParent.getMaslak())
                .religion(candidate.getReligion())
                .maritalStatus(candidate.getMaritalStatus())
                .education(candidate.getEducation())
                .quranLevel(candidate.getQuranLevel())
                .namaazRegularity(candidate.getNamaazRegularity())
                .previouslyMarried(candidate.getPreviouslyMarried())
                .professionType(candidate.getProfessionType())
                .professionTitle(candidate.getProfessionTitle())
                .mehrOffered(candidate.getMehrOffered())
                .mehrMinimumExpected(candidate.getMehrMinimumExpected())
                .houseType(candidate.getHouseType())
                .familyType(candidate.getFamilyType())
                .expectationsText(candidate.getExpectationsText())
                .hasApprovedPhoto(hasApprovedProfilePhoto(candidate.getId()))
                .match(match)
                // NEW
                .dateOfBirth(candidate.getDateOfBirth())
                .bloodGroup(candidate.getBloodGroup())
                .complexion(candidate.getComplexion())
                .bodyType(candidate.getBodyType())
                .motherTongue(candidate.getMotherTongue())
                .languagesKnown(candidate.getLanguagesKnown() != null ? new LinkedHashSet<>(candidate.getLanguagesKnown()) : Set.of())
                .diet(candidate.getDiet())
                .smoker(candidate.getSmoker())
                .drinker(candidate.getDrinker())
                .exerciseFrequency(candidate.getExerciseFrequency())
                .wearsHijab(candidate.getWearsHijab())
                .familyStatus(candidate.getFamilyStatus())
                .familyValues(candidate.getFamilyValues())
                .brothersCount(candidate.getBrothersCount())
                .sistersCount(candidate.getSistersCount())
                .interests(candidate.getInterests() != null ? new LinkedHashSet<>(candidate.getInterests()) : Set.of())
                .saved(saved)
                .proposalStatus(rel != null ? rel.proposalStatus() : null)
                .relationshipStatus(rel != null ? rel.relationshipStatus() : null)
                .relationshipStageLabel(rel != null ? rel.relationshipStageLabel() : null)
                .activeProposalId(rel != null ? rel.activeProposalId() : null)
                .activeRishtaRequestId(rel != null ? rel.activeRishtaRequestId() : null)
                .mutualInterest(mutualInterest)
                .authorizedPhotos(authorizedPhotos)
                .build();
    }

    private Specification<UserProfile> browseSpecification(
            UUID viewerUserId,
            UserSide requiredSide,
            BrowseProfileFilterRequest filter
    ) {
        return (root, query, cb) -> {
            Join<UserProfile, UserAccount> accountJoin = root.join("userAccount", JoinType.INNER);

            var predicate = cb.conjunction();

            predicate = cb.and(predicate, cb.equal(root.get("profileStatus"), ProfileStatus.LIVE));
            predicate = cb.and(predicate, cb.equal(accountJoin.get("side"), requiredSide));
            predicate = cb.and(predicate, cb.notEqual(accountJoin.get("id"), viewerUserId));
            predicate = cb.and(predicate, cb.or(
                    cb.isNull(accountJoin.get("accountStatus")),
                    cb.equal(cb.upper(accountJoin.get("accountStatus")), "ACTIVE")
            ));
            predicate = cb.and(predicate, ProfileAvailabilitySpecifications.notLocked().toPredicate(root, query, cb));

            Subquery<UUID> blockOutSubquery = query.subquery(UUID.class);
            Root<UserBlock> blockOutRoot = blockOutSubquery.from(UserBlock.class);
            blockOutSubquery.select(blockOutRoot.get("id")).where(
                    cb.equal(blockOutRoot.get("blockerUser").get("id"), viewerUserId),
                    cb.equal(blockOutRoot.get("blockedUser").get("id"), accountJoin.get("id"))
            );
            predicate = cb.and(predicate, cb.not(cb.exists(blockOutSubquery)));

            Subquery<UUID> blockInSubquery = query.subquery(UUID.class);
            Root<UserBlock> blockInRoot = blockInSubquery.from(UserBlock.class);
            blockInSubquery.select(blockInRoot.get("id")).where(
                    cb.equal(blockInRoot.get("blockerUser").get("id"), accountJoin.get("id")),
                    cb.equal(blockInRoot.get("blockedUser").get("id"), viewerUserId)
            );
            predicate = cb.and(predicate, cb.not(cb.exists(blockInSubquery)));

            if (filter.getMinAge() != null) {
                predicate = cb.and(predicate, cb.greaterThanOrEqualTo(root.get("candidateAge"), filter.getMinAge()));
            }

            if (filter.getMaxAge() != null) {
                predicate = cb.and(predicate, cb.lessThanOrEqualTo(root.get("candidateAge"), filter.getMaxAge()));
            }

            if (filter.getEducation() != null && !filter.getEducation().isBlank()) {
                predicate = cb.and(predicate, cb.equal(cb.lower(root.get("education")), filter.getEducation().toLowerCase()));
            }

            if (filter.getFamilyType() != null && !filter.getFamilyType().isBlank()) {
                predicate = cb.and(predicate, cb.equal(cb.lower(root.get("familyType")), filter.getFamilyType().toLowerCase()));
            }

            if (filter.getProfessionType() != null && !filter.getProfessionType().isBlank()) {
                predicate = cb.and(predicate, cb.equal(cb.lower(root.get("professionType")), filter.getProfessionType().toLowerCase()));
            }

            if (filter.getQuranLevel() != null && !filter.getQuranLevel().isBlank()) {
                predicate = cb.and(predicate, cb.equal(cb.lower(root.get("quranLevel")), filter.getQuranLevel().toLowerCase()));
            }

            if (filter.getNamaazRegularity() != null && !filter.getNamaazRegularity().isBlank()) {
                predicate = cb.and(predicate, cb.equal(cb.lower(root.get("namaazRegularity")), filter.getNamaazRegularity().toLowerCase()));
            }

            if (filter.getMaritalStatus() != null) {
                predicate = cb.and(predicate, cb.equal(root.get("maritalStatus"), filter.getMaritalStatus()));
            }

            if (filter.getMinIncome() != null) {
                predicate = cb.and(predicate, cb.greaterThanOrEqualTo(root.get("monthlyIncome"), filter.getMinIncome()));
            }

            if (filter.getMaxIncome() != null) {
                predicate = cb.and(predicate, cb.lessThanOrEqualTo(root.get("monthlyIncome"), filter.getMaxIncome()));
            }

            if (filter.getMinMehr() != null) {
                predicate = cb.and(predicate, cb.greaterThanOrEqualTo(root.get("mehrOffered"), filter.getMinMehr()));
            }

            if (filter.getMaxMehr() != null) {
                predicate = cb.and(predicate, cb.lessThanOrEqualTo(root.get("mehrOffered"), filter.getMaxMehr()));
            }

            if (hasParentFilter(filter)) {
                Subquery<UUID> subquery = query.subquery(UUID.class);
                Root<ParentProfile> parentRoot = subquery.from(ParentProfile.class);

                var parentPredicate = cb.equal(
                        parentRoot.get("userAccount").get("id"),
                        accountJoin.get("id")
                );

                if (filter.getCountry() != null && !filter.getCountry().isBlank()) {
                    parentPredicate = cb.and(parentPredicate,
                            cb.equal(cb.lower(parentRoot.get("country")), filter.getCountry().toLowerCase()));
                }

                if (filter.getState() != null && !filter.getState().isBlank()) {
                    parentPredicate = cb.and(parentPredicate,
                            cb.equal(cb.lower(parentRoot.get("state")), filter.getState().toLowerCase()));
                }

                if (filter.getDistrict() != null && !filter.getDistrict().isBlank()) {
                    parentPredicate = cb.and(parentPredicate,
                            cb.equal(cb.lower(parentRoot.get("district")), filter.getDistrict().toLowerCase()));
                }

                if (filter.getMaslak() != null && !filter.getMaslak().isBlank()) {
                    parentPredicate = cb.and(parentPredicate,
                            cb.equal(cb.lower(parentRoot.get("maslak")), filter.getMaslak().toLowerCase()));
                }

                subquery.select(parentRoot.get("userAccount").get("id"))
                        .where(parentPredicate);

                predicate = cb.and(predicate, cb.exists(subquery));
            }

            return predicate;
        };
    }

    private boolean hasParentFilter(BrowseProfileFilterRequest filter) {
        return hasText(filter.getCountry())
                || hasText(filter.getState())
                || hasText(filter.getDistrict())
                || hasText(filter.getMaslak());
    }

    private ProfileCardResponse toCard(
            UserProfile viewerProfile,
            ParentProfile viewerParent,
            UserPreferences viewerPreferences,
            UserProfile candidate,
            Map<UUID, RelationshipInfo> relationshipMap,
            Set<UUID> savedProfileIds,
            MatchInterestPair pair
    ){
        ParentProfile candidateParent = getViewerParent(candidate.getUserAccount().getId());

        MatchBreakdownResponse match = matchScoreService.calculate(
                viewerProfile,
                viewerParent,
                viewerPreferences,
                candidate,
                candidateParent
        );

        RelationshipInfo rel = relationshipMap.get(candidate.getId());
        UUID primaryAuthPhotoId = resolveAuthorizedPrimaryPhotoId(
                viewerProfile.getUserAccount().getId(),
                viewerProfile.getId(),
                candidate.getId()
        );

        return ProfileCardResponse.builder()
                .profileId(candidate.getId())
                .displayId(candidate.getDisplayId())
                .side(candidate.getUserAccount().getSide())
                .firstName(candidate.getCandidateFirstName())
                .candidateFirstName(candidate.getCandidateFirstName())
                .candidateAge(candidate.getCandidateAge())
                .candidateHeightCm(candidate.getCandidateHeightCm())
                .district(candidateParent.getDistrict())
                .state(candidateParent.getState())
                .maslak(candidateParent.getMaslak())
                .religion(candidate.getReligion())
                .maritalStatus(candidate.getMaritalStatus())
                .education(candidate.getEducation())
                .quranLevel(candidate.getQuranLevel())
                .namaazRegularity(candidate.getNamaazRegularity())
                .professionType(candidate.getProfessionType())
                .professionTitle(candidate.getProfessionTitle())
                .familyType(candidate.getFamilyType())
                .proposalStatus(rel != null ? rel.proposalStatus() : null)
                .relationshipStatus(rel != null ? rel.relationshipStatus() : null)
                .relationshipStageLabel(rel != null ? rel.relationshipStageLabel() : null)
                .activeProposalId(rel != null ? rel.activeProposalId() : null)
                .activeRishtaRequestId(rel != null ? rel.activeRishtaRequestId() : null)
                .houseType(candidate.getHouseType())
                .mehrOffered(candidate.getMehrOffered())
                .mehrMinimumExpected(candidate.getMehrMinimumExpected())
                .expectationsText(candidate.getExpectationsText())
                .saved(savedProfileIds.contains(candidate.getId()))
                .hasApprovedPhoto(hasApprovedProfilePhoto(candidate.getId()))
                .primaryAuthorizedPhotoId(primaryAuthPhotoId)
                .mutualState(pair != null && pair.getMutualState() != null ? pair.getMutualState().name() : null)
                .mutualStateLabel(pair != null && pair.getMutualState() != null ? MutualInterestService.toCustomerLabel(pair.getMutualState()) : null)
                .match(match)
                .build();
    }

    private UUID resolveAuthorizedPrimaryPhotoId(UUID viewerUserId, UUID viewerProfileId, UUID candidateProfileId) {
        return mediaFileRepository
                .findTopByUserProfileIdAndMediaTypeAndPrimaryTrueAndDeletedFalseOrderByCreatedAtDesc(
                        candidateProfileId,
                        MediaType.PROFILE_PHOTO
                )
                .filter(media -> mediaService.isMediaAuthorizedForViewer(viewerUserId, viewerProfileId, media))
                .map(MediaFile::getId)
                .orElse(null);
    }

    private Map<String, MatchInterestPair> loadPairMap(UUID viewerProfileId, List<UserProfile> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return Map.of();
        }
        List<String> keys = candidates.stream()
                .map(c -> CanonicalPairKey.pairKey(viewerProfileId, c.getId()))
                .toList();
        return mutualInterestService.findPairsByKeys(keys);
    }

    private boolean hasApprovedProfilePhoto(UUID profileId) {
        return mediaFileRepository
                .findByUserProfileIdAndMediaTypeAndPrimaryTrueAndDeletedFalse(profileId, MediaType.PROFILE_PHOTO)
                .filter(media -> media.getReviewStatus() == MediaReviewStatus.APPROVED)
                .filter(media -> media.getWhatsappConsent() != WhatsappConsent.NEVER
                        && media.getVisibility() != MediaVisibility.PRIVATE
                        && media.getVisibility() != MediaVisibility.INTERNAL_ONLY)
                .isPresent();
    }

    private UserAccount getViewerAccount(UUID userId) {
        return userAccountRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User account not found"));
    }

    private UserProfile getViewerProfile(UUID userId) {
        return userProfileRepository.findByUserAccountId(userId)
                .orElseThrow(() -> new EntityNotFoundException("User profile not found"));
    }

    private ParentProfile getViewerParent(UUID userId) {
        return parentProfileRepository.findByUserAccountId(userId)
                .orElseThrow(() -> new EntityNotFoundException("Parent profile not found"));
    }

    private UserPreferences getViewerPreferences(UUID profileId) {
        return userPreferencesRepository.findByUserProfileId(profileId)
                .orElseThrow(() -> new EntityNotFoundException("User preferences not found"));
    }

    private UserSide oppositeSide(UserSide side) {
        return side == UserSide.BOY ? UserSide.GIRL : UserSide.BOY;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    @Transactional(readOnly = true)
    public List<ProfileCardResponse> getTopMatches(int limit) {

        BrowseProfileFilterRequest filter =
                new BrowseProfileFilterRequest();

        filter.setPage(0);
        filter.setSize(limit);

        BrowseProfilesResponse response = browse(filter);

        return response.getProfiles();
    }

    private Map<UUID, RelationshipInfo> getRelationshipMap(UUID currentUserId) {
        Map<UUID, RelationshipInfo> result = new HashMap<>();

        List<RishtaRequest> sent = rishtaRequestRepository.findBySenderUserIdOrderByCreatedAtDesc(currentUserId);
        for (RishtaRequest rr : sent) {
            if (rr.getReceiverProfile() == null) continue;
            String status = rr.getStatus().name();
            result.putIfAbsent(
                    rr.getReceiverProfile().getId(),
                    new RelationshipInfo(
                            status,
                            status,
                            CustomerProposalService.toCustomerStageLabel(status),
                            null,
                            rr.getId()
                    )
            );
        }

        List<RishtaRequest> received = rishtaRequestRepository.findByReceiverUserIdOrderByCreatedAtDesc(currentUserId);
        for (RishtaRequest rr : received) {
            if (rr.getSenderProfile() == null) continue;
            String status = rr.getStatus().name();
            result.putIfAbsent(
                    rr.getSenderProfile().getId(),
                    new RelationshipInfo(
                            status,
                            status,
                            CustomerProposalService.toCustomerStageLabel(status),
                            null,
                            rr.getId()
                    )
            );
        }

        List<Proposal> proposals = proposalRepository.findAllForUserWithDetails(currentUserId);
        for (Proposal p : proposals) {
            boolean sentByViewer = p.getFromProfile().getUserAccount().getId().equals(currentUserId);
            UUID otherProfileId = sentByViewer ? p.getToProfile().getId() : p.getFromProfile().getId();
            String mappedCustomerStatus = CustomerProposalService.mapProposalToCustomerStatus(p.getStatus()).name();
            String exactStatus = p.getStatus().name();
            result.put(
                    otherProfileId,
                    new RelationshipInfo(
                            mappedCustomerStatus,
                            exactStatus,
                            CustomerProposalService.toCustomerStageLabel(exactStatus),
                            p.getId(),
                            p.getRishtaRequest() != null ? p.getRishtaRequest().getId() : null
                    )
            );
        }

        return result;
    }

    private Set<UUID> getSavedProfileIds(UUID userId) {

        return savedProfileRepository
                .findByUserAccountId(userId)
                .stream()
                .map(saved -> saved.getSavedProfile().getId())
                .collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public ProfileCardResponse getProfileCard(UUID profileId) {
        UUID viewerUserId = AuthUser.getCurrentUserId();

        UserProfile viewerProfile = getViewerProfile(viewerUserId);
        ParentProfile viewerParent = getViewerParent(viewerUserId);
        UserPreferences viewerPreferences = getViewerPreferences(viewerProfile.getId());

        UserProfile candidate = userProfileRepository.findById(profileId)
                .orElseThrow(() -> new EntityNotFoundException("Profile not found"));

        if (userSafetyService.isBlockedBetween(viewerUserId, candidate.getUserAccount().getId())) {
            throw new LifecycleConflictException("RELATIONSHIP_BLOCKED", "Profile is unavailable due to a safety block");
        }

        Map<UUID, RelationshipInfo> relationshipMap =
                getRelationshipMap(viewerUserId);

        Set<UUID> savedProfileIds =
                getSavedProfileIds(viewerUserId);

        MatchInterestPair pair = loadPairMap(viewerProfile.getId(), List.of(candidate))
                .get(CanonicalPairKey.pairKey(viewerProfile.getId(), candidate.getId()));

        return toCard(
                viewerProfile,
                viewerParent,
                viewerPreferences,
                candidate,
                relationshipMap,
                savedProfileIds,
                pair
        );
    }
}
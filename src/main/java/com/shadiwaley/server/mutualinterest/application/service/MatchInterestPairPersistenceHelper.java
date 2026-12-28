package com.shadiwaley.server.mutualinterest.application.service;

import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.mutualinterest.infrastructure.repository.MatchInterestPairRepository;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Concurrency-safe pair bootstrapper isolating unique-key insert races in REQUIRES_NEW.
 * When two requests race on the same pairKey, DataIntegrityViolationException propagates cleanly
 * out of this isolated transaction so callers re-read the committed row on a non-aborted connection.
 */
@Component
@RequiredArgsConstructor
public class MatchInterestPairPersistenceHelper {

    private final MatchInterestPairRepository pairRepository;
    private final UserProfileRepository userProfileRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insertPairIfAbsentInNewTx(UUID firstProfileId, UUID secondProfileId) {
        CanonicalPairKey key = CanonicalPairKey.of(firstProfileId, secondProfileId);
        if (pairRepository.findByPairKey(key.pairKey()).isPresent()) {
            return;
        }
        MatchInterestPair pair = new MatchInterestPair();
        pair.setPairKey(key.pairKey());
        pair.setProfileA(userProfileRepository.getReferenceById(key.profileAId()));
        pair.setProfileB(userProfileRepository.getReferenceById(key.profileBId()));
        pair.setSideADecision(SideInterestDecision.NO_RESPONSE);
        pair.setSideBDecision(SideInterestDecision.NO_RESPONSE);
        pair.setMutualState(MutualInterestState.NO_INTEREST);
        pair.setLastEvaluatedAt(Instant.now());
        pairRepository.saveAndFlush(pair);
    }
}

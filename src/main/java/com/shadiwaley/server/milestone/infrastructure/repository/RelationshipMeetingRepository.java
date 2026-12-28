package com.shadiwaley.server.milestone.infrastructure.repository;

import com.shadiwaley.server.milestone.domain.MeetingStatus;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMeeting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RelationshipMeetingRepository extends JpaRepository<RelationshipMeeting, UUID> {

    List<RelationshipMeeting> findByProposalIdOrderByRoundNumberDesc(UUID proposalId);

    Optional<RelationshipMeeting> findByIdAndProposalId(UUID meetingId, UUID proposalId);

    @Query("SELECT COALESCE(MAX(m.roundNumber), 0) FROM RelationshipMeeting m WHERE m.proposal.id = :proposalId")
    int findMaxRoundNumberByProposalId(@Param("proposalId") UUID proposalId);

    List<RelationshipMeeting> findByProposalIdAndStatusIn(UUID proposalId, List<MeetingStatus> statuses);
}

package com.shadiwaley.server.rishta.application.service;

import com.shadiwaley.server.notification.application.service.NotificationService;
import com.shadiwaley.server.notification.domain.NotificationType;
import com.shadiwaley.server.proposal.application.service.ProposalLifecycleService;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class RishtaExpiryJob {

    private final RishtaRequestRepository rishtaRequestRepository;
    private final NotificationService notificationService;
    private final ProposalRepository proposalRepository;
    private final ProposalLifecycleService proposalLifecycleService;

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void expireOldRequests() {
        var expired = rishtaRequestRepository.findByStatusAndExpiresAtBefore(
                RishtaRequestStatus.PENDING,
                Instant.now()
        );

        for (RishtaRequest request : expired) {
            request.setStatus(RishtaRequestStatus.EXPIRED);
            rishtaRequestRepository.save(request);

            proposalRepository.findByRishtaRequestId(request.getId()).ifPresent(proposal -> {
                if (proposal.getStatus() != ProposalStatus.ACCEPTED
                        && proposal.getStatus() != ProposalStatus.EXPIRED
                        && proposal.getStatus() != ProposalStatus.REJECTED
                        && proposal.getStatus() != ProposalStatus.CANCELLED
                        && proposal.getStatus() != ProposalStatus.NOT_INTERESTED) {
                    proposalLifecycleService.applyTransition(
                            proposal,
                            ProposalLifecycleService.TransitionCommand.builder()
                                    .proposalId(proposal.getId())
                                    .targetStatus(ProposalStatus.EXPIRED)
                                    .note("Linked rishta request expired due to no response")
                                    .actorType(LifecycleActorType.SYSTEM)
                                    .actorDisplayName("System")
                                    .pipelineContext(false)
                                    .syncLinkedRishtaRequest(false)
                                    .build()
                    );
                }
            });

            notificationService.create(
                    request.getSenderUser().getId(),
                    NotificationType.SYSTEM_MESSAGE,
                    "Rishta request expired",
                    "One of your pending rishta requests has expired because there was no response.",
                    "/rishta/sent",
                    request.getId()
            );
        }
    }
}
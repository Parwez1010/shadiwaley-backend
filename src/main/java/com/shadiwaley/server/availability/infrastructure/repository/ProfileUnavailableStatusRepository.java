package com.shadiwaley.server.availability.infrastructure.repository;

import com.shadiwaley.server.availability.infrastructure.entity.ProfileUnavailableStatusView;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ProfileUnavailableStatusRepository extends JpaRepository<ProfileUnavailableStatusView, String> {

    boolean existsByProfileId(UUID profileId);

    List<ProfileUnavailableStatusView> findByProfileIdIn(Collection<UUID> profileIds);
}

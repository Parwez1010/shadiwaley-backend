package com.shadiwaley.server.media.infrastructure.repository;

import com.shadiwaley.server.media.domain.MediaReviewStatus;
import com.shadiwaley.server.media.domain.MediaType;
import com.shadiwaley.server.media.infrastructure.entity.MediaFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MediaFileRepository extends JpaRepository<MediaFile, UUID> {

    List<MediaFile> findByUserAccountIdAndDeletedFalseOrderByCreatedAtDesc(UUID userAccountId);

    Optional<MediaFile> findByIdAndDeletedFalse(UUID id);

    Optional<MediaFile> findByUserProfileIdAndMediaTypeAndPrimaryTrueAndDeletedFalse(
            UUID userProfileId,
            MediaType mediaType
    );

    List<MediaFile> findByUserAccountIdAndMediaTypeAndDeletedFalse(
            UUID userAccountId,
            MediaType mediaType
    );

    long countByReviewStatusAndDeletedFalse(MediaReviewStatus reviewStatus);

    boolean existsByUserProfileIdAndMediaTypeAndReviewStatusAndDeletedFalse(
            UUID userProfileId,
            MediaType mediaType,
            MediaReviewStatus reviewStatus
    );

    List<MediaFile> findByUserProfileIdAndDeletedFalseOrderByCreatedAtDesc(UUID userProfileId);

    boolean existsByUserProfileIdAndMediaTypeAndDeletedFalse(UUID userProfileId, MediaType mediaType);

    Optional<MediaFile> findTopByUserProfileIdAndMediaTypeAndPrimaryTrueAndDeletedFalseOrderByCreatedAtDesc(
            UUID userProfileId,
            MediaType mediaType
    );

    @Query("""
        SELECT m FROM MediaFile m
        WHERE m.userProfile.id IN :userProfileIds
          AND m.mediaType = :mediaType
          AND m.primary = true
          AND m.deleted = false
        ORDER BY m.createdAt DESC
    """)
    List<MediaFile> findPrimaryMediaByUserProfileIdIn(
            @Param("userProfileIds") Collection<UUID> userProfileIds,
            @Param("mediaType") MediaType mediaType
    );
}

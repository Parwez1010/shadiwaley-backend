package com.shadiwaley.server.fastmatch.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class FastMatchShareResponse {
    private UUID recommendationId;
    private String recommendationBusinessId;
    private UUID shareAttemptId;
    private String shareText;
    private String whatsappLaunchUrl;
    private boolean photoIncluded;
    private String photoBlockedReason;
    private boolean shareConfirmed;
    private int shareCount;
}

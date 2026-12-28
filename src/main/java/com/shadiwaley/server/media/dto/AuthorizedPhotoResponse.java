package com.shadiwaley.server.media.dto;

import com.shadiwaley.server.media.domain.MediaType;
import com.shadiwaley.server.media.domain.WhatsappConsent;
import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class AuthorizedPhotoResponse {
    private UUID mediaId;
    private MediaType mediaType;
    private boolean primary;
    private WhatsappConsent whatsappConsent;
    private String viewUrl;
}

package com.shadiwaley.server.consent.domain;

public enum ConsentEvidenceSource {
    IN_APP_PORTAL,
    PHONE_CALL,
    VOICE_NOTE,
    WHATSAPP_CONFIRMATION,
    IN_PERSON_MEETING,
    SIGNED_DOCUMENT,
    LEGACY_RECORD;

    public static ConsentEvidenceSource fromRaw(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase().replace('-', '_').replace(' ', '_');
        return switch (normalized) {
            case "PHONE_CALL", "VERIFIED_PHONE_CONSENT", "PHONE", "CALL", "CRM_CALL" -> PHONE_CALL;
            case "VOICE_NOTE", "VOICE", "AUDIO_NOTE", "WHATSAPP_VOICE_NOTE", "VOICE_MESSAGE" -> VOICE_NOTE;
            case "WHATSAPP_CONFIRMATION", "WHATSAPP", "WHATSAPP_MANUAL", "WA_CONFIRMED" -> WHATSAPP_CONFIRMATION;
            case "IN_PERSON_MEETING", "IN_PERSON", "HOME_VISIT", "MEETING" -> IN_PERSON_MEETING;
            case "SIGNED_DOCUMENT", "DOCUMENT", "WRITTEN_DECLARATION" -> SIGNED_DOCUMENT;
            case "IN_APP_PORTAL", "PORTAL", "SELF_SERVICE", "CUSTOMER_PORTAL" -> IN_APP_PORTAL;
            case "LEGACY_RECORD" -> LEGACY_RECORD;
            default -> throw new IllegalArgumentException(
                    "Unsupported authorizationSource '" + raw + "'. Allowed: PHONE_CALL, VOICE_NOTE, WHATSAPP_CONFIRMATION, IN_PERSON_MEETING, SIGNED_DOCUMENT, IN_APP_PORTAL"
            );
        };
    }
}

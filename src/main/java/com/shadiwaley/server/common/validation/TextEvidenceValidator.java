package com.shadiwaley.server.common.validation;

import java.util.Locale;
import java.util.Set;

/**
 * Shared validation rules for free-text audit reasons and structured evidence references.
 */
public final class TextEvidenceValidator {

    public static final int DEFAULT_MIN_LENGTH = 4;
    public static final Set<String> TRIVIAL_VALUES = Set.of(
            "na", "n/a", "none", "ok", "okay", "yes", "no", "test", "nil", "null", "tbd"
    );

    private TextEvidenceValidator() {
    }

    public static boolean isMissingOrTrivial(String raw, int minLength) {
        if (raw == null || raw.isBlank()) {
            return true;
        }
        String trimmed = raw.trim();
        if (trimmed.length() < minLength) {
            return true;
        }
        return TRIVIAL_VALUES.contains(trimmed.toLowerCase(Locale.ROOT));
    }
}

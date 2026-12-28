package com.shadiwaley.server.rishtapipeline.domain;

public enum RishtaLifecyclePhase {
    MATCHING,
    ACTIVE,
    CONFIRMED,
    CLOSED;

    public String label() {
        return switch (this) {
            case MATCHING -> "Matching";
            case ACTIVE -> "Active";
            case CONFIRMED -> "Confirmed";
            case CLOSED -> "Closed";
        };
    }
}

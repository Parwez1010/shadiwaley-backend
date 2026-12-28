package com.shadiwaley.server.rishtapipeline.domain;

public enum RishtaLifecyclePhaseFilter {
    MATCHING,
    ACTIVE,
    CONFIRMED,
    CLOSED,
    ALL;

    public RishtaLifecyclePhase toLifecyclePhase() {
        return switch (this) {
            case MATCHING -> RishtaLifecyclePhase.MATCHING;
            case ACTIVE -> RishtaLifecyclePhase.ACTIVE;
            case CONFIRMED -> RishtaLifecyclePhase.CONFIRMED;
            case CLOSED -> RishtaLifecyclePhase.CLOSED;
            case ALL -> null;
        };
    }
}

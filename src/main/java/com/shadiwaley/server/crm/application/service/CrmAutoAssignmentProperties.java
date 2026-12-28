package com.shadiwaley.server.crm.application.service;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configurable weighted routing rules for auto-assigning CRM ownership on proposals.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.crm.auto-assign")
public class CrmAutoAssignmentProperties {

    /** Enable automatic CRM owner selection when a proposal has no explicit owner. */
    private boolean enabled = true;

    /** Score weight added when an agent's assigned district matches either family's district. */
    private int districtWeight = 50;

    /** Score weight added when an agent's assigned languages match either candidate's mother tongue. */
    private int languageWeight = 30;

    /**
     * When true, agents with neither district nor language match are skipped so the
     * proposal falls back to the unassigned queue. When false, least-loaded active
     * CRM agent is chosen as fallback to keep unassigned cases rare.
     */
    private boolean requireRegionOrLanguageMatch = false;

    /** Maximum concurrent active CRM cases per agent before falling back to unassigned queue. */
    private int maxActiveCasesPerAgent = 200;
}

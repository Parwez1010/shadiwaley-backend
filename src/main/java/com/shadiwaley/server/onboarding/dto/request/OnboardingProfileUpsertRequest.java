package com.shadiwaley.server.onboarding.dto.request;

import com.shadiwaley.server.revenue.dto.request.OnboardingPlanRequest;
import lombok.Getter;
import lombok.Setter;
import jakarta.validation.Valid;

@Getter
@Setter
public class OnboardingProfileUpsertRequest {
    private ParentInfoRequest parent;
    @Valid
    private ProfileInfoRequest profile;
    private PreferenceInfoRequest preferences;
    private OnboardingPlanRequest plan;
}

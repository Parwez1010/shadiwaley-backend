package com.shadiwaley.server.onboarding.validation;

import com.shadiwaley.server.onboarding.dto.request.ProfileInfoRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.LocalDate;
import java.time.Period;

public class ProfileAgeValidator implements ConstraintValidator<ValidProfileAge, ProfileInfoRequest> {
    @Override
    public boolean isValid(ProfileInfoRequest profile, ConstraintValidatorContext context) {
        if (profile == null) return true;

        // Match the update service: a supplied date of birth takes precedence over age.
        boolean hasDateOfBirth = profile.getDateOfBirth() != null;
        if (!hasDateOfBirth && profile.getCandidateAge() == null) return true;
        int age = hasDateOfBirth
                ? Period.between(profile.getDateOfBirth(),
                    LocalDate.now(context.getClockProvider().getClock())).getYears()
                : profile.getCandidateAge().intValue();
        if (age >= 18 && age <= 60) return true;

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(hasDateOfBirth
                        ? "Date of birth must give an age between 18 and 60 years"
                        : "Candidate age must be between 18 and 60 years")
                .addPropertyNode(hasDateOfBirth ? "dateOfBirth" : "candidateAge")
                .addConstraintViolation();
        return false;
    }
}

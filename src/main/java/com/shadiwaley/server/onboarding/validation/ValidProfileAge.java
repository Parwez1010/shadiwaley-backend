package com.shadiwaley.server.onboarding.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(TYPE)
@Retention(RUNTIME)
@Constraint(validatedBy = ProfileAgeValidator.class)
public @interface ValidProfileAge {
    String message() default "Candidate age must be between 18 and 60 years";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}

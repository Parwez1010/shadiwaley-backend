package com.shadiwaley.server.revenue.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

/** Price-only publication inherits all purchased duration/feature terms. */
public record PublishPriceRequest(
        @NotNull UUID expectedCurrentVersionId,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal amount,
        @NotBlank @Pattern(regexp = "INR") String currency,
        @NotBlank @Size(max = 2000) String changeReason) { }

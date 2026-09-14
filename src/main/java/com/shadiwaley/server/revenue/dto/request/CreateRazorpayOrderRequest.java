package com.shadiwaley.server.revenue.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateRazorpayOrderRequest {
    private java.util.UUID planVersionId;
    @NotBlank
    private String planCode;
}

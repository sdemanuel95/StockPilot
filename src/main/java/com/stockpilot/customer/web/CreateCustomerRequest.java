package com.stockpilot.customer.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Customer creation payload; email must be unique")
public record CreateCustomerRequest(
        @Schema(description = "Customer name", example = "Acme Corp")
        @NotBlank @Size(max = 200) String name,

        @Schema(description = "Unique email address", example = "buyer@acme.com")
        @NotBlank @Email @Size(max = 254) String email,

        @Schema(description = "Optional phone number", example = "+54 11 5555")
        @Size(max = 40) String phone
) {
}

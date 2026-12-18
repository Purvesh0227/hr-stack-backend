package com.hrstack.hr_stack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameOrganizationRequest(
        @NotBlank(message = "Company name is required")
        @Size(max = 200, message = "Company name is too long")
        String name) {
}
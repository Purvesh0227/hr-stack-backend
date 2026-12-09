package com.hrstack.hr_stack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Add Company form (no documents here, those are added on the detail page). */
public record CreateOrganizationRequest(

        @NotBlank(message = "Company name is required")
        @Size(min = 2, max = 200, message = "Company name must be 2 to 200 characters")
        String name,

        @NotBlank(message = "Owner first name is required")
        @Size(max = 100, message = "First name is too long")
        @Pattern(regexp = "^\\S+$", message = "First name must not contain spaces")
        String ownerFirstName,

        @NotBlank(message = "Owner last name is required")
        @Size(max = 100, message = "Last name is too long")
        @Pattern(regexp = "^\\S+$", message = "Last name must not contain spaces")
        String ownerLastName,

        @NotBlank(message = "Owner email is required")
        @Size(max = 255, message = "Email is too long")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
                message = "invalid email format")
        String ownerEmail) {
}
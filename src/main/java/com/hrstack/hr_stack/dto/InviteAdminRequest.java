package com.hrstack.hr_stack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record InviteAdminRequest(

        @NotBlank(message = "First name is required")
        @Size(max = 100, message = "First name is too long")
        @Pattern(regexp = "^\\S+$", message = "First name must not contain spaces")
        String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 100, message = "Last name is too long")
        @Pattern(regexp = "^\\S+$", message = "Last name must not contain spaces")
        String lastName,

        @NotBlank(message = "Email is required")
        @Size(max = 255, message = "Email is too long")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
                message = "invalid email format")
        String email) {
}
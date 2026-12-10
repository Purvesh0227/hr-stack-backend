package com.hrstack.hr_stack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Reason for reject / suspend / document reject. */
public record ReasonRequest(

        @NotBlank(message = "Please enter a reason")
        @Size(max = 500, message = "Reason must be 500 characters or less")
        String reason) {
}
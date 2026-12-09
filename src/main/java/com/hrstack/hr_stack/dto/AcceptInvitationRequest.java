package com.hrstack.hr_stack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Set Password form. Same password and mobile rules as the Employee entity. */
public record AcceptInvitationRequest(

        @NotBlank(message = "Invitation token is required")
        @Size(max = 100, message = "Invalid invitation token")
        String token,

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "^[0-9]{10}$", message = "Mobile number must be 10 digits")
        String mobile,

        @NotBlank(message = "Password is required")
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#$%^&+=!.*_-]).{8,}$",
                message = "Password must be at least 8 characters and include an"
                        + " uppercase letter, a lowercase letter, a digit, and a special character")
        String password) {

    // Keeps the password out of logs if this object is ever printed
    @Override
    public String toString() {
        return "AcceptInvitationRequest[hidden]";
    }
}
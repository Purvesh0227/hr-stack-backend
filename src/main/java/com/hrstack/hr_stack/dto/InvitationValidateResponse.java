package com.hrstack.hr_stack.dto;

/** What the Set Password page shows before the person types anything. */
public record InvitationValidateResponse(
        String organizationName,
        String email,
        String role,
        String firstName,
        String lastName) {
}
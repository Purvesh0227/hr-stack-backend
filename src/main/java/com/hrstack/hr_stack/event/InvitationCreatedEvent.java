package com.hrstack.hr_stack.event;

import java.util.UUID;

public record InvitationCreatedEvent(
        UUID organizationId,
        String organizationName,
        String email,
        String firstName,
        String role,
        String rawToken,
        long expiresOn) {

    @Override
    public String toString() {
        return "InvitationCreatedEvent[organizationId=" + organizationId + "]";
    }
}
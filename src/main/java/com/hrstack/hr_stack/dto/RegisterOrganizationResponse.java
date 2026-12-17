package com.hrstack.hr_stack.dto;

import java.util.UUID;

public record RegisterOrganizationResponse(
        UUID organizationId,
        String orgName,
        String status,
        String message) {
}
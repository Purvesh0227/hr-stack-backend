package com.hrstack.hr_stack.dto;

import java.util.UUID;

public record OrganizationAuditItem(
        String action,
        String details,
        Long createdOn,
        UUID actorId) {
}
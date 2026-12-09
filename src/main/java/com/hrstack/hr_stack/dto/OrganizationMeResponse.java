package com.hrstack.hr_stack.dto;

import java.util.UUID;

public record OrganizationMeResponse(
        UUID id,
        String name,
        String status,
        String rejectionReason,
        String suspendReason
) {}
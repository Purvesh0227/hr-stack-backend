package com.hrstack.hr_stack.dto;

import java.util.UUID;

public record OrganizationMeResponse(
        UUID id,
        String name,
        String orgCode,
        String status,
        String rejectionReason,
        String suspendReason,
        String logoUrl,
        String primaryColor
) {}
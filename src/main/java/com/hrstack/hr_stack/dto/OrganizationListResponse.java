package com.hrstack.hr_stack.dto;

import java.util.UUID;

public record OrganizationListResponse(
        UUID id,
        String name,
        String orgCode,
        String status,
        long adminCount,
        long createdAt
) {}
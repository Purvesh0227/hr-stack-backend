package com.hrstack.hr_stack.dto;

import java.util.UUID;

public record OrganizationListItem(
        UUID id,
        String name,
        String orgCode,
        String status,
        String docsStatus,
        long adminCount,
        Long createdOn) {
}
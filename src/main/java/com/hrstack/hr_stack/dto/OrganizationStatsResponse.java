package com.hrstack.hr_stack.dto;

/** Numbers for the system admin dashboard cards. */
public record OrganizationStatsResponse(
        long total,
        long active,
        long pendingApproval,
        long suspended,
        long documentsPending) {
}
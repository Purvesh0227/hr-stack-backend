package com.hrstack.hr_stack.dto;

import java.util.List;
import java.util.UUID;

public record OrganizationDetailResponse(
        UUID id,
        String name,
        String orgCode,
        String status,
        String source,
        String rejectionReason,
        String suspendReason,
        Long approvedOn,
        Long createdOn,
        long employeeCount,
        List<DocumentView> documents,
        List<AdminView> admins) {

    public record DocumentView(
            String docType,
            String docNumberMasked,
            String status,
            String remark,
            Long uploadedOn,
            Long verifiedOn) {
    }

    public record AdminView(
            UUID id,
            String empId,
            String firstName,
            String lastName,
            String email,
            String status) {
    }
}
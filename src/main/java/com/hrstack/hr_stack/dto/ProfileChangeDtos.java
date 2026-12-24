package com.hrstack.hr_stack.dto;

import java.time.LocalDate;
import java.util.UUID;

public final class ProfileChangeDtos {
    private ProfileChangeDtos() {}

    public record UpdatePersonalRequest(
            String address,
            String emergencyContactName,
            String emergencyContactPhone
    ) {}

    public record RequestChangeRequest(
            String fieldName,
            String newValue
    ) {}

    public record ChangeResponse(
            UUID id,
            String empId,
            String employeeName,
            String fieldName,
            String oldValue,
            String newValue,
            String status,
            String adminNote,
            Long createdOn
    ) {}

    public record PendingCountResponse(long pending) {}
}
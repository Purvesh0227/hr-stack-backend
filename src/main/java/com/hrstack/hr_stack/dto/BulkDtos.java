package com.hrstack.hr_stack.dto;

import java.util.List;

public final class BulkDtos {
    private BulkDtos() {}

    public record BulkInviteRow(
            int row,
            String firstName,
            String lastName,
            String email,
            String status,   // OK | INVALID | SKIPPED
            String message
    ) {}

    public record BulkInviteResult(
            int total,
            int valid,
            int invalid,
            List<BulkInviteRow> rows,
            List<BulkInviteRow> imported
    ) {}

    public record BulkSalarySkipped(String empId, String reason) {}

    public record BulkSalaryResult(
            int totalCandidates,
            int generated,
            int skipped,
            List<BulkSalarySkipped> skippedList
    ) {}
}
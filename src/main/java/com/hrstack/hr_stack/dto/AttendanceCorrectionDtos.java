package com.hrstack.hr_stack.dto;

import com.hrstack.hr_stack.entity.AttendanceCorrectionRequest;

import java.time.LocalDate;
import java.util.UUID;

public final class AttendanceCorrectionDtos {

    private AttendanceCorrectionDtos() {}

    /** Employee submits this. */
    public record CreateCorrectionRequest(
            LocalDate attendanceDate,
            String requestedStatus,      // PRESENT | ABSENT
            String reason,
            String proofObjectKey        // optional
    ) {}

    /** Admin approves/rejects with an optional note. */
    public record ReviewCorrectionRequest(
            String adminNote
    ) {}

    /** Response shape for list + single. */
    public record CorrectionResponse(
            UUID id,
            String empId,
            String employeeName,
            UUID attendanceUuid,
            LocalDate attendanceDate,
            String currentStatus,
            String requestedStatus,
            String reason,
            String proofObjectKey,
            String status,
            String adminNote,
            Long createdOn,
            Long reviewedOn
    ) {
        public static CorrectionResponse of(AttendanceCorrectionRequest r, String employeeName) {
            return new CorrectionResponse(
                    r.getId(),
                    r.getEmpId(),
                    employeeName,
                    r.getAttendanceUuid(),
                    r.getAttendanceDate(),
                    r.getCurrentStatus(),
                    r.getRequestedStatus(),
                    r.getReason(),
                    r.getProofObjectKey(),
                    r.getStatus(),
                    r.getAdminNote(),
                    r.getCreatedOn(),
                    r.getReviewedOn()
            );
        }
    }

    public record PendingCountResponse(long pending) {}
}
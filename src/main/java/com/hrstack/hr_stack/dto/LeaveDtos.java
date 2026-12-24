package com.hrstack.hr_stack.dto;

import com.hrstack.hr_stack.entity.LeaveRequest;

import java.time.LocalDate;
import java.util.UUID;

public final class LeaveDtos {
    private LeaveDtos() {}

    public record ApplyLeaveRequest(
            String leaveType,
            LocalDate fromDate,
            LocalDate toDate,
            String reason
    ) {}

    public record ReviewLeaveRequest(String adminNote) {}

    public record LeaveRequestResponse(
            UUID id,
            String empId,
            String employeeName,
            String leaveType,
            LocalDate fromDate,
            LocalDate toDate,
            int days,
            String reason,
            String status,
            String adminNote,
            Long createdOn
    ) {
        public static LeaveRequestResponse of(LeaveRequest r, String employeeName) {
            return new LeaveRequestResponse(
                    r.getId(), r.getEmpId(), employeeName, r.getLeaveType(),
                    r.getFromDate(), r.getToDate(), r.getDays(), r.getReason(),
                    r.getStatus(), r.getAdminNote(), r.getCreatedOn());
        }
    }

    public record LeaveBalanceResponse(
            String leaveType,
            String leaveTypeName,
            int allocated,
            int used,
            int remaining,
            boolean paid
    ) {}

    public record CalendarEntry(
            String empId,
            String employeeName,
            LocalDate fromDate,
            LocalDate toDate,
            String leaveType
    ) {}
}
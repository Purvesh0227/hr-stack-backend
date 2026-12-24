package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.LeaveDtos.*;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.entity.*;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class LeaveService {

    private final LeaveTypeRepository typeRepo;
    private final LeaveBalanceRepository balanceRepo;
    private final LeaveRequestRepository requestRepo;
    private final EmployeeRepository employeeRepo;
    private final OrganizationAuditService auditService;
    private final InAppNotificationService notificationService;

    public LeaveService(
            LeaveTypeRepository typeRepo,
            LeaveBalanceRepository balanceRepo,
            LeaveRequestRepository requestRepo,
            EmployeeRepository employeeRepo,
            OrganizationAuditService auditService,
            InAppNotificationService notificationService) {
        this.typeRepo = typeRepo;
        this.balanceRepo = balanceRepo;
        this.requestRepo = requestRepo;
        this.employeeRepo = employeeRepo;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    // =========================================================
    // Employee: balances
    // =========================================================
    @Transactional
    public List<LeaveBalanceResponse> getMyBalances(String email) {
        Employee employee = requireCaller(email);
        return buildBalances(employee, LocalDate.now().getYear());
    }

    private List<LeaveBalanceResponse> buildBalances(Employee employee, int year) {
        List<LeaveType> types = typeRepo.findAll();
        List<LeaveBalanceResponse> out = new ArrayList<>();

        for (LeaveType t : types) {
            LeaveBalance b = balanceRepo
                    .findByEmployeeIdAndYearAndLeaveType(employee.getId(), year, t.getCode())
                    .orElseGet(() -> ensureBalance(employee, year, t));

            int allocated = b.getAllocated();
            int used = b.getUsed();
            int remaining = t.isPaid() ? Math.max(0, allocated - used) : Integer.MAX_VALUE;

            out.add(new LeaveBalanceResponse(
                    t.getCode(), t.getName(), allocated, used, remaining, t.isPaid()));
        }
        return out;
    }

    private LeaveBalance ensureBalance(Employee employee, int year, LeaveType type) {
        LeaveBalance b = new LeaveBalance();
        b.setOrganizationId(employee.getOrganizationId());
        b.setEmployeeId(employee.getId());
        b.setEmpId(employee.getEmpId());
        b.setYear(year);
        b.setLeaveType(type.getCode());
        b.setAllocated(type.getDefaultAnnualDays());
        b.setUsed(0);
        return balanceRepo.save(b);
    }

    // =========================================================
    // Employee: apply
    // =========================================================
    @Transactional
    public LeaveRequestResponse apply(String email, ApplyLeaveRequest req) {
        Employee employee = requireCaller(email);
        UUID orgId = requireOrg(employee);

        if (req == null || req.fromDate() == null || req.toDate() == null) {
            throw new BadRequestException("fromDate and toDate are required");
        }
        if (req.toDate().isBefore(req.fromDate())) {
            throw new BadRequestException("toDate must be after fromDate");
        }
        if (req.reason() == null || req.reason().isBlank()) {
            throw new BadRequestException("reason is required");
        }
        String reason = req.reason().trim();
        if (reason.length() > 1000) {
            throw new BadRequestException("reason must be 1000 characters or less");
        }

        String typeCode = req.leaveType() == null ? "" : req.leaveType().trim().toUpperCase();
        LeaveType type = typeRepo.findById(typeCode)
                .orElseThrow(() -> new BadRequestException("Invalid leave type: " + typeCode));

        int calendarDays = (int) ChronoUnit.DAYS.between(req.fromDate(), req.toDate()) + 1;
        if (calendarDays > 30) {
            throw new BadRequestException("Leave cannot exceed 30 consecutive days");
        }

        // Overlap check — PENDING or APPROVED requests for the same dates
        boolean overlap = requestRepo
                .existsByEmpIdAndStatusInAndFromDateLessThanEqualAndToDateGreaterThanEqual(
                        employee.getEmpId(),
                        List.of("PENDING", "APPROVED"),
                        req.toDate(),
                        req.fromDate());
        if (overlap) {
            throw new BadRequestException("You already have a leave request overlapping these dates");
        }

        int year = req.fromDate().getYear();
        if (type.isPaid()) {
            LeaveBalance balance = balanceRepo
                    .findByEmployeeIdAndYearAndLeaveType(employee.getId(), year, type.getCode())
                    .orElseGet(() -> ensureBalance(employee, year, type));

            if (balance.getUsed() + calendarDays > balance.getAllocated()) {
                throw new BadRequestException(
                        "Insufficient " + type.getName() + " balance (remaining: "
                                + (balance.getAllocated() - balance.getUsed()) + ")");
            }
        }

        long now = System.currentTimeMillis();
        LeaveRequest r = new LeaveRequest();
        r.setOrganizationId(orgId);
        r.setEmployeeId(employee.getId());
        r.setEmpId(employee.getEmpId());
        r.setLeaveType(type.getCode());
        r.setFromDate(req.fromDate());
        r.setToDate(req.toDate());
        r.setDays(calendarDays);
        r.setReason(reason);
        r.setStatus("PENDING");
        r.setCreatedOn(now);

        LeaveRequest saved = requestRepo.save(r);

        // Notify admins
        List<Employee> admins = employeeRepo
                .findByOrganizationIdAndRoleIgnoreCase(orgId, "ADMIN");
        String name = fullName(employee);
        for (Employee admin : admins) {
            notificationService.createNotification(
                    admin.getId(),
                    "LEAVE",
                    name + " applied for " + type.getName() + " (" + calendarDays
                            + " day(s), " + req.fromDate() + " → " + req.toDate() + ")");
        }

        return LeaveRequestResponse.of(saved, name);
    }

    // =========================================================
    // Employee: my leaves
    // =========================================================
    public List<LeaveRequestResponse> listMine(String email) {
        Employee employee = requireCaller(email);
        String name = fullName(employee);
        return requestRepo.findByEmpIdOrderByCreatedOnDesc(employee.getEmpId())
                .stream()
                .map(r -> LeaveRequestResponse.of(r, name))
                .toList();
    }

    // =========================================================
    // Admin: list requests (paged)
    // =========================================================
    public PageResponse<LeaveRequestResponse> listForOrg(String adminEmail, String status,
                                                         int page, int size) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        String safeStatus = status == null ? "" : status.trim().toUpperCase();
        if (!safeStatus.isEmpty()
                && !safeStatus.equals("PENDING")
                && !safeStatus.equals("APPROVED")
                && !safeStatus.equals("REJECTED")) {
            throw new BadRequestException("Invalid status filter");
        }

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<LeaveRequest> pageResult = requestRepo.searchForOrg(orgId, safeStatus, pageable);

        return PageResponse.from(pageResult.map(r -> {
            String name = employeeRepo.findByEmpId(r.getEmpId())
                    .map(LeaveService::fullName)
                    .orElse("");
            return LeaveRequestResponse.of(r, name);
        }));
    }

    // =========================================================
    // Admin: approve
    // =========================================================
    @Transactional
    public LeaveRequestResponse approve(String adminEmail, UUID id, ReviewLeaveRequest req) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        LeaveRequest r = requestRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found"));
        if (!"PENDING".equals(r.getStatus())) {
            throw new BadRequestException("Request is already " + r.getStatus());
        }

        LeaveType type = typeRepo.findById(r.getLeaveType())
                .orElseThrow(() -> new BadRequestException("Leave type not found"));

        Employee target = employeeRepo.findByEmpId(r.getEmpId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        int year = r.getFromDate().getYear();
        if (type.isPaid()) {
            LeaveBalance balance = balanceRepo
                    .findByEmployeeIdAndYearAndLeaveType(target.getId(), year, type.getCode())
                    .orElseGet(() -> ensureBalance(target, year, type));

            if (balance.getUsed() + r.getDays() > balance.getAllocated()) {
                throw new BadRequestException("Insufficient balance to approve this request");
            }
            balance.setUsed(balance.getUsed() + r.getDays());
            balanceRepo.save(balance);
        }

        long now = System.currentTimeMillis();
        r.setStatus("APPROVED");
        r.setAdminNote(req != null && req.adminNote() != null ? req.adminNote().trim() : null);
        r.setReviewedBy(admin.getId());
        r.setReviewedOn(now);
        r.setUpdatedOn(now);
        LeaveRequest saved = requestRepo.save(r);

        auditService.log(orgId, admin.getId(),
                "LEAVE_APPROVED",
                r.getEmpId() + " " + r.getLeaveType() + " " + r.getFromDate() + " → " + r.getToDate());
        notificationService.createNotification(
                target.getId(), "LEAVE",
                "Your " + type.getName() + " for " + r.getFromDate() + " → " + r.getToDate()
                        + " was approved.");

        return LeaveRequestResponse.of(saved, fullName(target));
    }

    // =========================================================
    // Admin: reject
    // =========================================================
    @Transactional
    public LeaveRequestResponse reject(String adminEmail, UUID id, ReviewLeaveRequest req) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        LeaveRequest r = requestRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found"));
        if (!"PENDING".equals(r.getStatus())) {
            throw new BadRequestException("Request is already " + r.getStatus());
        }

        long now = System.currentTimeMillis();
        r.setStatus("REJECTED");
        r.setAdminNote(req != null && req.adminNote() != null ? req.adminNote().trim() : null);
        r.setReviewedBy(admin.getId());
        r.setReviewedOn(now);
        r.setUpdatedOn(now);
        LeaveRequest saved = requestRepo.save(r);

        auditService.log(orgId, admin.getId(),
                "LEAVE_REJECTED",
                r.getEmpId() + " " + r.getLeaveType() + " " + r.getFromDate() + " → " + r.getToDate());
        employeeRepo.findByEmpId(r.getEmpId()).ifPresent(target ->
                notificationService.createNotification(
                        target.getId(), "LEAVE",
                        "Your " + r.getLeaveType() + " leave for " + r.getFromDate()
                                + " → " + r.getToDate() + " was rejected."));

        return LeaveRequestResponse.of(saved,
                employeeRepo.findByEmpId(r.getEmpId()).map(LeaveService::fullName).orElse(""));
    }

    // =========================================================
    // Admin: calendar (approved leaves in a month)
    // =========================================================
    public List<CalendarEntry> calendarForMonth(String adminEmail, int year, int month) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);
        YearMonth ym = YearMonth.of(year, month);
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();

        return requestRepo.findAllApprovedInRangeForOrg(orgId, from, to)
                .stream()
                .map(r -> {
                    String name = employeeRepo.findByEmpId(r.getEmpId())
                            .map(LeaveService::fullName).orElse("");
                    return new CalendarEntry(r.getEmpId(), name,
                            r.getFromDate(), r.getToDate(), r.getLeaveType());
                })
                .toList();
    }

    // =========================================================
    // Salary integration — return approved paid leave dates for the employee/month
    // =========================================================
    public Set<LocalDate> paidLeaveDatesInMonth(String empId, UUID orgId, YearMonth month) {
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        Set<LocalDate> dates = new HashSet<>();
        for (LeaveRequest r : requestRepo.findApprovedInRange(empId, orgId, from, to)) {
            LeaveType type = typeRepo.findById(r.getLeaveType()).orElse(null);
            if (type == null || !type.isPaid()) continue;
            LocalDate d = r.getFromDate();
            while (!d.isAfter(r.getToDate())) {
                if (d.getDayOfWeek() != DayOfWeek.SATURDAY
                        && d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                    dates.add(d);
                }
                d = d.plusDays(1);
            }
        }
        return dates;
    }

    // =========================================================
    // helpers
    // =========================================================
    private static String fullName(Employee e) {
        String f = e.getFirstName() == null ? "" : e.getFirstName();
        String l = e.getLastName() == null ? "" : e.getLastName();
        return (f + " " + l).trim();
    }

    private Employee requireCaller(String email) {
        return employeeRepo.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
    }

    private Employee requireAdmin(String email) {
        Employee e = requireCaller(email);
        if (!"ADMIN".equalsIgnoreCase(e.getRole())) {
            throw new AccessDeniedException("Access denied. You are not Admin");
        }
        return e;
    }

    private UUID requireOrg(Employee employee) {
        UUID orgId = employee.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException("No organization linked to this account");
        }
        return orgId;
    }
}
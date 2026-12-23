package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.AttendanceCorrectionDtos.*;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.entity.Attendance;
import com.hrstack.hr_stack.entity.AttendanceCorrectionRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.AttendanceCorrectionRequestRepository;
import com.hrstack.hr_stack.repository.AttendanceRepository;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.util.SearchUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AttendanceCorrectionService {

    private static final Set<String> ALLOWED_STATUSES = Set.of("PRESENT", "ABSENT");
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 50;

    private final AttendanceCorrectionRequestRepository correctionRepository;
    private final AttendanceRepository attendanceRepository;
    private final EmployeeRepository employeeRepository;
    private final OrganizationAuditService auditService;
    private final InAppNotificationService notificationService;
    private final MinioStorageService storageService;

    @Value("${s3.temp-bucket:temp-bucket}")
    private String tempBucket;

    public AttendanceCorrectionService(
            AttendanceCorrectionRequestRepository correctionRepository,
            AttendanceRepository attendanceRepository,
            EmployeeRepository employeeRepository,
            OrganizationAuditService auditService,
            InAppNotificationService notificationService,
            MinioStorageService storageService) {
        this.correctionRepository = correctionRepository;
        this.attendanceRepository = attendanceRepository;
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.storageService = storageService;
    }

    // =========================================================
    // Employee: presigned upload URL for proof (optional)
    // =========================================================
    public String createProofUploadUrl(String email, String fileName, String contentType) {

        Employee employee = requireCaller(email);
        if (fileName == null || fileName.isBlank()) {
            throw new BadRequestException("fileName is required");
        }
        if (contentType == null || contentType.isBlank()) {
            throw new BadRequestException("contentType is required");
        }

        String safeName = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        String objectKey = "attendance-corrections/"
                + employee.getOrganizationId() + "/"
                + employee.getId() + "/"
                + System.currentTimeMillis() + "-" + safeName;

        return storageService.getPresignedUploadUrl(tempBucket, objectKey);
    }


    // Employee: submit a correction request
    @Transactional
    public CorrectionResponse submit(String email, CreateCorrectionRequest request) {

        Employee employee = requireCaller(email);
        UUID orgId = requireOrg(employee);

        if (request == null || request.attendanceDate() == null) {
            throw new BadRequestException("attendanceDate is required");
        }
        if (request.requestedStatus() == null
                || !ALLOWED_STATUSES.contains(request.requestedStatus().toUpperCase())) {
            throw new BadRequestException("requestedStatus must be PRESENT or ABSENT");
        }
        if (request.reason() == null || request.reason().isBlank()) {
            throw new BadRequestException("reason is required");
        }
        String reason = request.reason().trim();
        if (reason.length() > 1000) {
            throw new BadRequestException("reason must be 1000 characters or less");
        }

        LocalDate date = request.attendanceDate();
        if (date.isAfter(LocalDate.now())) {
            throw new BadRequestException("Cannot request a correction for a future date");
        }

        // duplicate guard: one PENDING request per employee per date
        if (correctionRepository.existsByEmpIdAndAttendanceDateAndStatus(
                employee.getEmpId(), date, "PENDING")) {
            throw new BadRequestException(
                    "A pending correction request already exists for " + date);
        }

        // current status: look up attendance for that date (if any)
        Attendance existing = findAttendanceForDate(employee, date);
        String currentStatus = existing != null ? existing.getStatus() : "ABSENT";

        // If the requested status equals the current status, nothing to correct
        if (currentStatus.equalsIgnoreCase(request.requestedStatus())) {
            throw new BadRequestException(
                    "The record for " + date + " is already " + currentStatus);
        }

        AttendanceCorrectionRequest r = new AttendanceCorrectionRequest();
        r.setOrganizationId(orgId);
        r.setEmployeeId(employee.getId());
        r.setEmpId(employee.getEmpId());
        r.setAttendanceUuid(existing != null ? existing.getUuid() : null);
        r.setAttendanceDate(date);
        r.setCurrentStatus(currentStatus);
        r.setRequestedStatus(request.requestedStatus().toUpperCase());
        r.setReason(reason);
        r.setProofObjectKey(
                request.proofObjectKey() == null || request.proofObjectKey().isBlank()
                        ? null : request.proofObjectKey().trim());
        r.setStatus("PENDING");
        r.setCreatedOn(System.currentTimeMillis());

        AttendanceCorrectionRequest saved = correctionRepository.save(r);
        return CorrectionResponse.of(saved,
                fullName(employee));
    }

    // =========================================================
    // Employee: my requests
    // =========================================================
    public List<CorrectionResponse> listMine(String email) {
        Employee employee = requireCaller(email);
        return correctionRepository.findByEmpIdOrderByCreatedOnDesc(employee.getEmpId())
                .stream()
                .map(r -> CorrectionResponse.of(r, fullName(employee)))
                .toList();
    }

    // =========================================================
    // Admin: list requests (org-scoped, paginated)
    // =========================================================
    public PageResponse<CorrectionResponse> listForOrg(
            String adminEmail,
            String status,
            String search,
            int page,
            int size) {

        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        String safeStatus = status == null ? "" : status.trim().toUpperCase();
        if (!safeStatus.isEmpty()
                && !safeStatus.equals("PENDING")
                && !safeStatus.equals("APPROVED")
                && !safeStatus.equals("REJECTED")) {
            throw new BadRequestException("Invalid status filter");
        }

        String term = search == null ? "" : search.trim();
        if (term.length() > MAX_SEARCH_LENGTH) {
            term = term.substring(0, MAX_SEARCH_LENGTH);
        }

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE));

        Page<AttendanceCorrectionRequest> result = correctionRepository.searchForOrg(
                orgId, safeStatus, SearchUtils.toLikePattern(term), pageable);

        return PageResponse.from(result.map(r -> {
            String name = employeeRepository.findByEmpId(r.getEmpId())
                    .map(AttendanceCorrectionService::fullName)
                    .orElse("");
            return CorrectionResponse.of(r, name);
        }));
    }

    // =========================================================
    // Admin: pending count for badge
    // =========================================================
    public PendingCountResponse pendingCount(String adminEmail) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);
        long count = correctionRepository.countByOrganizationIdAndStatus(orgId, "PENDING");
        return new PendingCountResponse(count);
    }

    // =========================================================
    // Admin: approve
    // =========================================================
    @Transactional
    public CorrectionResponse approve(String adminEmail, UUID id, ReviewCorrectionRequest request) {

        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        AttendanceCorrectionRequest r = correctionRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Correction request not found"));

        if (!"PENDING".equals(r.getStatus())) {
            throw new BadRequestException("Request is already " + r.getStatus());
        }

        Employee target = employeeRepository.findByEmpId(r.getEmpId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        long now = System.currentTimeMillis();
        LocalDate date = r.getAttendanceDate();

        // Always re-query the CURRENT attendance record for that date.
        // Do NOT trust r.getAttendanceUuid() — it may be stale or null.
        Attendance attendance = findAttendanceForDate(target, date);

        if (attendance == null) {
            // Create a new attendance row for that date
            Attendance a = new Attendance();
            a.setEmpId(target.getEmpId());
            a.setOrganizationId(orgId);
            a.setAttendanceDate(date);
            // markedOn = start-of-day millis so date-range queries see it
            a.setMarkedOn(date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
            a.setStatus(r.getRequestedStatus());
            a.setMethod("CORRECTION");
            attendanceRepository.save(a);
        } else {
            attendance.setStatus(r.getRequestedStatus());
            attendance.setMethod("CORRECTION");
            // Also set attendanceDate if it was null (legacy row)
            if (attendance.getAttendanceDate() == null) {
                attendance.setAttendanceDate(date);
            }
            attendanceRepository.save(attendance);
        }

        r.setStatus("APPROVED");
        r.setAdminNote(request != null && request.adminNote() != null
                ? request.adminNote().trim() : null);
        r.setReviewedBy(admin.getId());
        r.setReviewedOn(now);
        r.setUpdatedOn(now);
        AttendanceCorrectionRequest saved = correctionRepository.save(r);

        auditService.log(orgId, admin.getId(),
                "ATTENDANCE_CORRECTION_APPROVED",
                "Correction " + id + " for " + target.getEmpId() + " on " + date
                        + " → " + r.getRequestedStatus());

        notificationService.createNotification(
                target.getId(),
                "ATTENDANCE",
                "Your attendance correction for " + date + " was approved ("
                        + r.getRequestedStatus() + ").");

        return CorrectionResponse.of(saved, fullName(target));
    }

    // =========================================================
    // Admin: reject
    // =========================================================
    @Transactional
    public CorrectionResponse reject(String adminEmail, UUID id, ReviewCorrectionRequest request) {

        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        AttendanceCorrectionRequest r = correctionRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Correction request not found"));

        if (!"PENDING".equals(r.getStatus())) {
            throw new BadRequestException("Request is already " + r.getStatus());
        }

        long now = System.currentTimeMillis();

        r.setStatus("REJECTED");
        r.setAdminNote(request != null && request.adminNote() != null
                ? request.adminNote().trim() : null);
        r.setReviewedBy(admin.getId());
        r.setReviewedOn(now);
        r.setUpdatedOn(now);
        AttendanceCorrectionRequest saved = correctionRepository.save(r);

        auditService.log(orgId, admin.getId(),
                "ATTENDANCE_CORRECTION_REJECTED",
                "Correction " + id + " for " + r.getEmpId() + " on "
                        + r.getAttendanceDate() + " rejected");

        Employee target = employeeRepository.findByEmpId(r.getEmpId()).orElse(null);
        if (target != null) {
            notificationService.createNotification(
                    target.getId(),
                    "ATTENDANCE",
                    "Your attendance correction for " + r.getAttendanceDate()
                            + " was rejected.");
        }

        return CorrectionResponse.of(saved, target != null ? fullName(target) : "");
    }

    // =========================================================
    // helpers
    // =========================================================

    /**
     * Find the attendance record for an employee on a given date.
     * Primary match: attendanceDate (LocalDate column).
     * Fallback: markedOn (epoch millis) in the day range — for legacy rows
     * where attendanceDate was not populated (e.g. older OTP/QR rows).
     */
    private Attendance findAttendanceForDate(Employee employee, LocalDate date) {
        List<Attendance> matches = attendanceRepository.findByEmpId(employee.getEmpId());

        // 1) Preferred: attendanceDate == date
        for (Attendance a : matches) {
            if (a.getAttendanceDate() != null && a.getAttendanceDate().equals(date)) {
                return a;
            }
        }

        // 2) Fallback: attendanceDate is null but markedOn falls within the day
        long startOfDay = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long endOfDay = date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();

        for (Attendance a : matches) {
            if (a.getAttendanceDate() == null
                    && a.getMarkedOn() != null
                    && a.getMarkedOn() >= startOfDay
                    && a.getMarkedOn() < endOfDay) {
                return a;
            }
        }

        return null;
    }

    private static String fullName(Employee e) {
        String f = e.getFirstName() == null ? "" : e.getFirstName();
        String l = e.getLastName() == null ? "" : e.getLastName();
        return (f + " " + l).trim();
    }

    private Employee requireCaller(String email) {
        return employeeRepository.findByEmail(email)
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
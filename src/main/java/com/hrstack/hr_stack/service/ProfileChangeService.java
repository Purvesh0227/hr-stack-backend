package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.dto.ProfileChangeDtos.ChangeResponse;
import com.hrstack.hr_stack.dto.ProfileChangeDtos.PendingCountResponse;
import com.hrstack.hr_stack.dto.ProfileChangeDtos.RequestChangeRequest;
import com.hrstack.hr_stack.dto.ProfileChangeDtos.UpdatePersonalRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.ProfileChangeRequest;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.ProfileChangeRequestRepository;
import com.hrstack.hr_stack.util.SearchUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ProfileChangeService {

    private static final Set<String> SENSITIVE_FIELDS =
            Set.of("panNumber", "bankAccountNumber", "bankIfscCode", "bankName");
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 50;

    private final ProfileChangeRequestRepository requestRepository;
    private final EmployeeRepository employeeRepository;
    private final OrganizationAuditService auditService;
    private final InAppNotificationService notificationService;

    public ProfileChangeService(
            ProfileChangeRequestRepository requestRepository,
            EmployeeRepository employeeRepository,
            OrganizationAuditService auditService,
            InAppNotificationService notificationService) {
        this.requestRepository = requestRepository;
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    // =========================================================
    // Employee: immediate personal fields
    // =========================================================
    @Transactional
    public Employee updatePersonalFields(String email, UpdatePersonalRequest req) {
        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        if (req == null) {
            throw new BadRequestException("Request body is required");
        }
        if (req.address() != null) employee.setAddress(req.address().trim());
        if (req.emergencyContactName() != null) employee.setEmergencyContactName(req.emergencyContactName().trim());
        if (req.emergencyContactPhone() != null) employee.setEmergencyContactPhone(req.emergencyContactPhone().trim());
        employee.setUpdatedOn(System.currentTimeMillis());

        return employeeRepository.save(employee);
    }

    // =========================================================
    // Employee: submit sensitive field change request
    // =========================================================
    @Transactional
    public ChangeResponse submitChange(String email, RequestChangeRequest req) {
        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        UUID orgId = requireOrg(employee);

        if (req == null || req.fieldName() == null) {
            throw new BadRequestException("fieldName is required");
        }
        String field = req.fieldName().trim();
        if (!SENSITIVE_FIELDS.contains(field)) {
            throw new BadRequestException("Field requires approval is not valid: " + field);
        }
        if (req.newValue() == null || req.newValue().isBlank()) {
            throw new BadRequestException("newValue is required");
        }

        String value = req.newValue().trim();

        if ("bankIfscCode".equals(field)) {
            if (!value.matches("^[A-Z]{4}0[A-Z0-9]{6}$")) {
                throw new BadRequestException(
                        "IFSC code must be 11 characters (e.g. ABCD0123456).");
            }
        }

        if ("panNumber".equals(field)) {
            if (!value.matches("^[A-Z]{5}[0-9]{4}[A-Z]$")) {
                throw new BadRequestException(
                        "PAN must be 10 characters (e.g. ABCDE1234F).");
            }
        }

        if ("bankAccountNumber".equals(field)) {
            if (value.length() < 6 || value.length() > 30) {
                throw new BadRequestException(
                        "Account number must be 6-30 characters.");
            }
        }

        if ("bankName".equals(field)) {
            if (value.length() > 100) {
                throw new BadRequestException(
                        "Bank name must be 100 characters or less.");
            }
        }

        if (requestRepository.existsByEmpIdAndFieldNameAndStatus(
                employee.getEmpId(), field, "PENDING")) {
            throw new BadRequestException("A pending request already exists for this field");
        }

        ProfileChangeRequest r = new ProfileChangeRequest();
        r.setOrganizationId(orgId);
        r.setEmployeeId(employee.getId());
        r.setEmpId(employee.getEmpId());
        r.setFieldName(field);
        r.setOldValue(getFieldValue(employee, field));
        r.setNewValue(req.newValue().trim());
        r.setStatus("PENDING");
        r.setCreatedOn(System.currentTimeMillis());

        ProfileChangeRequest saved = requestRepository.save(r);
        // TASK 092: notify org admins only once when the first pending change is submitted
        long pendingForThisEmployee = requestRepository
                .findAllByOrganizationIdAndEmpIdAndStatus(orgId, employee.getEmpId(), "PENDING")
                .size();

        if (pendingForThisEmployee == 1) {
            List<Employee> admins = employeeRepository
                    .findByOrganizationIdAndRoleIgnoreCase(orgId, "ADMIN");
            String empName = fullName(employee);
            for (Employee admin : admins) {
                notificationService.createNotification(
                        admin.getId(),
                        "PROFILE",
                        empName + " (" + employee.getEmpId()
                                + ") submitted profile changes for approval.");
            }
        }
        return mapToResponse(saved, employee);
    }

    // =========================================================
    // Admin: list + count
    // =========================================================
    public PageResponse<ChangeResponse> listForOrg(
            String adminEmail, String status, String search, int page, int size) {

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

        Page<ProfileChangeRequest> result = requestRepository.searchForOrg(
                orgId, safeStatus, SearchUtils.toLikePattern(term), pageable);

        return PageResponse.from(result.map(r -> {
            String name = employeeRepository.findByEmpId(r.getEmpId())
                    .map(ProfileChangeService::fullName)
                    .orElse("");
            return mapToResponse(r, name);
        }));
    }

    public long pendingCount(String adminEmail) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);
        return requestRepository.countByOrganizationIdAndStatus(orgId, "PENDING");
    }

    // =========================================================
    // Admin: approve / reject
    // =========================================================
    @Transactional
    public ChangeResponse approve(String adminEmail, UUID id, String note) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        ProfileChangeRequest r = requestRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));
        if (!"PENDING".equals(r.getStatus())) {
            throw new BadRequestException("Request is already " + r.getStatus());
        }

        Employee target = employeeRepository.findByEmpId(r.getEmpId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        long now = System.currentTimeMillis();
        switch (r.getFieldName()) {
            case "panNumber" ->
                    employeeRepository.updatePanNumber(target.getEmpId(), r.getNewValue(), now);
            case "bankAccountNumber" ->
                    employeeRepository.updateBankAccountNumber(target.getEmpId(), r.getNewValue(), now);
            case "bankIfscCode" ->
                    employeeRepository.updateBankIfscCode(target.getEmpId(), r.getNewValue(), now);
            case "bankName" ->
                    employeeRepository.updateBankName(target.getEmpId(), r.getNewValue(), now);
            default -> throw new BadRequestException("Unknown field: " + r.getFieldName());
        }

        r.setStatus("APPROVED");
        r.setAdminNote(note);
        r.setReviewedBy(admin.getId());
        r.setReviewedOn(now);
        r.setUpdatedOn(now);
        ProfileChangeRequest saved = requestRepository.save(r);

        auditService.log(orgId, admin.getId(),
                "PROFILE_CHANGE_APPROVED",
                "Field: " + r.getFieldName() + " for " + r.getEmpId());

        notificationService.createNotification(
                target.getId(),
                "PROFILE",
                "Your profile change for " + r.getFieldName() + " was approved.");

        return mapToResponse(saved, target);
    }

    @Transactional
    public ChangeResponse reject(String adminEmail, UUID id, String note) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        ProfileChangeRequest r = requestRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));
        if (!"PENDING".equals(r.getStatus())) {
            throw new BadRequestException("Request is already " + r.getStatus());
        }

        long now = System.currentTimeMillis();
        r.setStatus("REJECTED");
        r.setAdminNote(note);
        r.setReviewedBy(admin.getId());
        r.setReviewedOn(now);
        r.setUpdatedOn(now);
        ProfileChangeRequest saved = requestRepository.save(r);

        auditService.log(orgId, admin.getId(),
                "PROFILE_CHANGE_REJECTED",
                "Field: " + r.getFieldName() + " for " + r.getEmpId());

        Employee target = employeeRepository.findByEmpId(r.getEmpId()).orElse(null);
        if (target != null) {
            notificationService.createNotification(
                    target.getId(),
                    "PROFILE",
                    "Your profile change for " + r.getFieldName() + " was rejected.");
        }

        return mapToResponse(saved, target);
    }

    // Group by employee — returns one item per employee with a list of field changes
    public java.util.List<java.util.Map<String, Object>> listGroupedForOrg(String adminEmail, String status) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);
        String safeStatus = status == null ? "" : status.trim().toUpperCase();

        java.util.List<ProfileChangeRequest> all =
                requestRepository.findAllByOrganizationIdAndStatus(orgId, safeStatus);

        java.util.Map<String, java.util.List<ProfileChangeRequest>> byEmp = new java.util.LinkedHashMap<>();
        for (ProfileChangeRequest r : all) {
            byEmp.computeIfAbsent(r.getEmpId(), k -> new java.util.ArrayList<>()).add(r);
        }

        java.util.List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
        for (java.util.Map.Entry<String, java.util.List<ProfileChangeRequest>> e : byEmp.entrySet()) {
            String empId = e.getKey();
            String name = employeeRepository.findByEmpId(empId)
                    .map(ProfileChangeService::fullName).orElse("");
            java.util.List<com.hrstack.hr_stack.dto.ProfileChangeDtos.ChangeResponse> fields =
                    e.getValue().stream().map(r -> mapToResponse(r, name)).toList();
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("empId", empId);
            row.put("employeeName", name);
            row.put("status", e.getValue().get(0).getStatus());
            row.put("createdOn", e.getValue().stream()
                    .mapToLong(ProfileChangeRequest::getCreatedOn).min().orElse(0L));
            row.put("changes", fields);
            out.add(row);
        }
        return out;
    }

    @Transactional
    public void approveAllForEmployee(String adminEmail, String empId, String note) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        java.util.List<ProfileChangeRequest> pending =
                requestRepository.findAllByOrganizationIdAndEmpIdAndStatus(orgId, empId, "PENDING");
        if (pending.isEmpty()) {
            throw new BadRequestException("No pending requests for " + empId);
        }

        Employee target = employeeRepository.findByEmpId(empId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        long now = System.currentTimeMillis();
        for (ProfileChangeRequest r : pending) {
            switch (r.getFieldName()) {
                case "panNumber" ->
                        employeeRepository.updatePanNumber(empId, r.getNewValue(), now);
                case "bankAccountNumber" ->
                        employeeRepository.updateBankAccountNumber(empId, r.getNewValue(), now);
                case "bankIfscCode" ->
                        employeeRepository.updateBankIfscCode(empId, r.getNewValue(), now);
                case "bankName" ->
                        employeeRepository.updateBankName(empId, r.getNewValue(), now);
            }
            r.setStatus("APPROVED");
            r.setAdminNote(note);
            r.setReviewedBy(admin.getId());
            r.setReviewedOn(now);
            r.setUpdatedOn(now);
            requestRepository.save(r);
        }

        auditService.log(orgId, admin.getId(),
                "PROFILE_CHANGE_APPROVED",
                "All pending changes approved for " + empId);
        notificationService.createNotification(target.getId(), "PROFILE",
                "Your profile changes were approved.");
    }

    @Transactional
    public void rejectAllForEmployee(String adminEmail, String empId, String note) {
        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        java.util.List<ProfileChangeRequest> pending =
                requestRepository.findAllByOrganizationIdAndEmpIdAndStatus(orgId, empId, "PENDING");
        if (pending.isEmpty()) {
            throw new BadRequestException("No pending requests for " + empId);
        }

        long now = System.currentTimeMillis();
        for (ProfileChangeRequest r : pending) {
            r.setStatus("REJECTED");
            r.setAdminNote(note);
            r.setReviewedBy(admin.getId());
            r.setReviewedOn(now);
            r.setUpdatedOn(now);
            requestRepository.save(r);
        }

        auditService.log(orgId, admin.getId(),
                "PROFILE_CHANGE_REJECTED",
                "All pending changes rejected for " + empId);

        employeeRepository.findByEmpId(empId).ifPresent(target ->
                notificationService.createNotification(target.getId(), "PROFILE",
                        "Your profile changes were rejected."));
    }

    // =========================================================
    // helpers
    // =========================================================
    private String getFieldValue(Employee e, String field) {
        return switch (field) {
            case "panNumber" -> e.getPanNumber();
            case "bankAccountNumber" -> e.getBankAccountNumber();
            case "bankIfscCode" -> e.getBankIfscCode();
            case "bankName" -> e.getBankName();
            default -> null;
        };
    }

    private void applyFieldValue(Employee e, String field, String value) {
        switch (field) {
            case "panNumber" -> e.setPanNumber(value);
            case "bankAccountNumber" -> e.setBankAccountNumber(value);
            case "bankIfscCode" -> e.setBankIfscCode(value);
            case "bankName" -> e.setBankName(value);
        }
    }

    private ChangeResponse mapToResponse(ProfileChangeRequest r, Employee e) {
        return mapToResponse(r, fullName(e));
    }

    private ChangeResponse mapToResponse(ProfileChangeRequest r, String employeeName) {
        return new ChangeResponse(
                r.getId(), r.getEmpId(), employeeName,
                r.getFieldName(), r.getOldValue(), r.getNewValue(),
                r.getStatus(), r.getAdminNote(), r.getCreatedOn());
    }

    private static String fullName(Employee e) {
        String f = e == null || e.getFirstName() == null ? "" : e.getFirstName();
        String l = e == null || e.getLastName() == null ? "" : e.getLastName();
        return (f + " " + l).trim();
    }

    private Employee requireAdmin(String email) {
        Employee e = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        if (!"ADMIN".equalsIgnoreCase(e.getRole())) {
            throw new AccessDeniedException("Access denied. You are not Admin");
        }
        return e;
    }

    private UUID requireOrg(Employee e) {
        if (e.getOrganizationId() == null) {
            throw new BadRequestException("No organization linked to this account");
        }
        return e.getOrganizationId();
    }
}
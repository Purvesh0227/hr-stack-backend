package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.BulkDtos.*;
import com.hrstack.hr_stack.dto.InviteAdminRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.SalarySlip;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.InvitationRepository;
import com.hrstack.hr_stack.repository.SalarySlipRepository;
import com.hrstack.hr_stack.repository.SalaryStructureRepository;
import com.hrstack.hr_stack.util.CsvUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class BulkService {

    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern NO_SPACES = Pattern.compile("^\\S+$");
    private static final int MAX_ROWS = 500;

    private final EmployeeRepository employeeRepository;
    private final InvitationRepository invitationRepository;
    private final SalarySlipRepository salarySlipRepository;
    private final SalaryStructureRepository salaryStructureRepository;
    private final InvitationService invitationService;
    private final SalaryCalculationService salaryCalculationService;
    private final OrganizationAuditService auditService;

    public BulkService(
            EmployeeRepository employeeRepository,
            InvitationRepository invitationRepository,
            SalarySlipRepository salarySlipRepository,
            SalaryStructureRepository salaryStructureRepository,
            InvitationService invitationService,
            SalaryCalculationService salaryCalculationService,
            OrganizationAuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.invitationRepository = invitationRepository;
        this.salarySlipRepository = salarySlipRepository;
        this.salaryStructureRepository = salaryStructureRepository;
        this.invitationService = invitationService;
        this.salaryCalculationService = salaryCalculationService;
        this.auditService = auditService;
    }

    // =========================================================
    // Employee CSV invite
    // =========================================================
    public BulkInviteResult bulkInviteEmployees(String adminEmail, InputStream csv) {

        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        List<String> lines = CsvUtil.readLines(csv);
        if (lines.isEmpty()) throw new BadRequestException("CSV is empty");
        if (lines.size() - 1 > MAX_ROWS) {
            throw new BadRequestException("CSV exceeds " + MAX_ROWS + " rows");
        }

        // Header check
        List<String> header = CsvUtil.parseLine(lines.get(0));
        if (header.size() < 3
                || !"firstname".equalsIgnoreCase(header.get(0).replace(" ", ""))
                || !"lastname".equalsIgnoreCase(header.get(1).replace(" ", ""))
                || !"email".equalsIgnoreCase(header.get(2).replace(" ", ""))) {
            throw new BadRequestException("CSV header must be: firstName,lastName,email");
        }

        List<BulkInviteRow> results = new ArrayList<>();
        int valid = 0, invalid = 0;

        for (int i = 1; i < lines.size(); i++) {
            int rowNum = i + 1;
            List<String> cols = CsvUtil.parseLine(lines.get(i));
            if (cols.size() < 3) {
                results.add(new BulkInviteRow(rowNum, "", "", "", "INVALID", "Not enough columns"));
                invalid++;
                continue;
            }
            String first = cols.get(0).trim();
            String last = cols.get(1).trim();
            String email = cols.get(2).trim().toLowerCase();

            String err = validateRow(first, last, email);
            if (err != null) {
                results.add(new BulkInviteRow(rowNum, first, last, email, "INVALID", err));
                invalid++;
                continue;
            }
            // live invite exists for this email anywhere
            if (invitationRepository.existsLiveByEmail(email, System.currentTimeMillis())) {
                results.add(new BulkInviteRow(rowNum, first, last, email, "SKIPPED",
                        "A pending invitation already exists for this email"));
                invalid++;
                continue;
            }
            results.add(new BulkInviteRow(rowNum, first, last, email, "OK", ""));
            valid++;
        }

        return new BulkInviteResult(lines.size() - 1, valid, invalid, results, List.of());
    }

    @Transactional
    public BulkInviteResult bulkInviteEmployeesImport(String adminEmail, InputStream csv) {

        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        BulkInviteResult validated = bulkInviteEmployees(adminEmail, csv);
        List<BulkInviteRow> imported = new ArrayList<>();
        int importedCount = 0;

        for (BulkInviteRow row : validated.rows()) {
            if (!"OK".equals(row.status())) continue;
            try {
                invitationService.inviteEmployee(orgId,
                        new InviteAdminRequest(row.firstName(), row.lastName(), row.email()),
                        admin.getId());
                imported.add(new BulkInviteRow(row.row(), row.firstName(), row.lastName(),
                        row.email(), "IMPORTED", "Invitation sent"));
                importedCount++;
            } catch (Exception e) {
                imported.add(new BulkInviteRow(row.row(), row.firstName(), row.lastName(),
                        row.email(), "SKIPPED", e.getMessage()));
            }
        }

        auditService.log(orgId, admin.getId(), "BULK_INVITE",
                "Bulk invited " + importedCount + " employee(s)");

        return new BulkInviteResult(validated.total(), validated.valid(), validated.invalid(),
                validated.rows(), imported);
    }

    public String employeeTemplateCsv() {
        return "firstName,lastName,email\n"
                + "Jane,Doe,jane.doe@example.com\n"
                + "John,Smith,john.smith@example.com\n";
    }

    // =========================================================
    // Admin CSV invite (optional — same template, role = ADMIN)
    // =========================================================
    @Transactional
    public BulkInviteResult bulkInviteAdminsImport(String adminEmail, InputStream csv) {

        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        BulkInviteResult validated = bulkInviteEmployees(adminEmail, csv);
        List<BulkInviteRow> imported = new ArrayList<>();
        int importedCount = 0;

        for (BulkInviteRow row : validated.rows()) {
            if (!"OK".equals(row.status())) continue;
            try {
                invitationService.inviteAdminByOrgAdmin(orgId,
                        new InviteAdminRequest(row.firstName(), row.lastName(), row.email()),
                        admin.getId());
                imported.add(new BulkInviteRow(row.row(), row.firstName(), row.lastName(),
                        row.email(), "IMPORTED", "Admin invitation sent"));
                importedCount++;
            } catch (Exception e) {
                imported.add(new BulkInviteRow(row.row(), row.firstName(), row.lastName(),
                        row.email(), "SKIPPED", e.getMessage()));
            }
        }

        auditService.log(orgId, admin.getId(), "BULK_ADMIN_INVITE",
                "Bulk invited " + importedCount + " admin(s)");

        return new BulkInviteResult(validated.total(), validated.valid(), validated.invalid(),
                validated.rows(), imported);
    }

    public String adminTemplateCsv() {
        return "firstName,lastName,email\n"
                + "Jane,Admin,jane.admin@example.com\n";
    }

    // =========================================================
    // Bulk salary generate for all active employees
    // =========================================================
    @Transactional
    public BulkSalaryResult bulkGenerateSalary(String adminEmail, int month, int year) {

        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        List<Employee> employees = employeeRepository
                .findByOrganizationIdAndRoleIgnoreCaseAndStatusIgnoreCase(
                        orgId, "EMPLOYEE", "ACTIVE");

        List<BulkSalarySkipped> skipped = new ArrayList<>();
        int generated = 0;

        for (Employee e : employees) {
            String empId = e.getEmpId();
            try {
                if (salaryStructureRepository.findByEmpIdAndOrganizationId(empId, orgId).isEmpty()) {
                    skipped.add(new BulkSalarySkipped(empId, "No salary structure"));
                    continue;
                }
                if (salarySlipRepository.findByEmpIdAndMonthAndYear(empId, month, year).isPresent()) {
                    skipped.add(new BulkSalarySkipped(empId, "Slip already exists"));
                    continue;
                }
                SalarySlip slip = salaryCalculationService.generateSalary(empId, month, year);
                if (slip != null) generated++;
            } catch (Exception ex) {
                skipped.add(new BulkSalarySkipped(empId, ex.getMessage()));
            }
        }

        auditService.log(orgId, admin.getId(), "BULK_SALARY_GENERATE",
                "Generated " + generated + " slip(s) for " + month + "/" + year);

        return new BulkSalaryResult(employees.size(), generated, skipped.size(), skipped);
    }

    // =========================================================
    // helpers
    // =========================================================
    private String validateRow(String first, String last, String email) {
        if (first.isEmpty() || last.isEmpty() || email.isEmpty()) {
            return "Missing required field(s)";
        }
        if (first.length() > 100 || last.length() > 100) {
            return "Name too long";
        }
        if (!NO_SPACES.matcher(first).matches() || !NO_SPACES.matcher(last).matches()) {
            return "Name must not contain spaces";
        }
        if (!EMAIL.matcher(email).matches()) {
            return "Invalid email format";
        }
        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            return "Email already exists as a user";
        }
        return null;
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
        UUID orgId = e.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException("No organization linked to this account");
        }
        return orgId;
    }
}
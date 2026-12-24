package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.PayrollReportDtos.*;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.SalarySlip;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.SalarySlipRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PayrollReportService {

    private final SalarySlipRepository salarySlipRepository;
    private final EmployeeRepository employeeRepository;

    public PayrollReportService(SalarySlipRepository salarySlipRepository,
                                EmployeeRepository employeeRepository) {
        this.salarySlipRepository = salarySlipRepository;
        this.employeeRepository = employeeRepository;
    }

    public PayrollReportResponse buildReport(String adminEmail, int month, int year) {

        Employee admin = requireAdmin(adminEmail);
        UUID orgId = requireOrg(admin);

        if (month < 1 || month > 12) {
            throw new BadRequestException("Invalid month");
        }
        if (year < 2000 || year > 2100) {
            throw new BadRequestException("Invalid year");
        }

        List<SalarySlip> slips =
                salarySlipRepository.findByOrganizationIdAndMonthAndYear(orgId, month, year);

        Map<String, String> names = new HashMap<>();
        if (!slips.isEmpty()) {
            for (Employee e : employeeRepository.findByOrganizationIdAndRoleIgnoreCase(orgId, "EMPLOYEE")) {
                names.put(e.getEmpId(), fullName(e));
            }
            // admins too (rarely have salary slips, but cover)
            for (Employee e : employeeRepository.findByOrganizationIdAndRoleIgnoreCase(orgId, "ADMIN")) {
                names.putIfAbsent(e.getEmpId(), fullName(e));
            }
        }

        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalDeductions = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;

        List<DisbursementRow> disbursements = new ArrayList<>();
        List<DeductionRow> deductions = new ArrayList<>();

        for (SalarySlip s : slips) {
            BigDecimal gross = nz(s.getGrossSalary());
            BigDecimal ded = nz(s.getDeduction());
            BigDecimal net = nz(s.getNetSalary());

            totalGross = totalGross.add(gross);
            totalDeductions = totalDeductions.add(ded);
            totalNet = totalNet.add(net);

            String name = names.getOrDefault(s.getEmpId(), "");

            disbursements.add(new DisbursementRow(
                    s.getEmpId(), name, gross, ded, net));

            BigDecimal percent = gross.compareTo(BigDecimal.ZERO) > 0
                    ? ded.multiply(BigDecimal.valueOf(100))
                    .divide(gross, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            deductions.add(new DeductionRow(
                    s.getEmpId(), name, ded, percent));
        }

        BigDecimal avgNet = slips.isEmpty()
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : totalNet.divide(BigDecimal.valueOf(slips.size()), 2, RoundingMode.HALF_UP);

        SummaryTotals summary = new SummaryTotals(
                slips.size(),
                totalGross.setScale(2, RoundingMode.HALF_UP),
                totalDeductions.setScale(2, RoundingMode.HALF_UP),
                totalNet.setScale(2, RoundingMode.HALF_UP),
                avgNet
        );

        return new PayrollReportResponse(month, year, summary, disbursements, deductions);
    }

    /** CSV export — Disbursement sheet. */
    public String exportDisbursementCsv(String adminEmail, int month, int year) {
        PayrollReportResponse r = buildReport(adminEmail, month, year);
        StringBuilder sb = new StringBuilder();
        sb.append("Employee ID,Employee Name,Gross Salary,Deductions,Net Salary\n");
        for (DisbursementRow row : r.disbursements()) {
            sb.append(csv(row.empId())).append(',')
                    .append(csv(row.employeeName())).append(',')
                    .append(row.grossSalary()).append(',')
                    .append(row.deduction()).append(',')
                    .append(row.netSalary()).append('\n');
        }
        // Summary row at bottom
        SummaryTotals s = r.summary();
        sb.append("TOTAL,").append(s.employeeCount()).append(" employees,")
                .append(s.totalGross()).append(',')
                .append(s.totalDeductions()).append(',')
                .append(s.totalNet()).append('\n');
        return sb.toString();
    }

    /** CSV export — Deduction sheet. */
    public String exportDeductionCsv(String adminEmail, int month, int year) {
        PayrollReportResponse r = buildReport(adminEmail, month, year);
        StringBuilder sb = new StringBuilder();
        sb.append("Employee ID,Employee Name,Total Deductions,% of Gross\n");
        for (DeductionRow row : r.deductions()) {
            sb.append(csv(row.empId())).append(',')
                    .append(csv(row.employeeName())).append(',')
                    .append(row.totalDeduction()).append(',')
                    .append(row.percentOfGross()).append("%\n");
        }
        return sb.toString();
    }

    // ---------------- helpers ----------------
    private static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

    private static String csv(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static String fullName(Employee e) {
        String f = e.getFirstName() == null ? "" : e.getFirstName();
        String l = e.getLastName() == null ? "" : e.getLastName();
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
        UUID orgId = e.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException("No organization linked to this account");
        }
        return orgId;
    }
}
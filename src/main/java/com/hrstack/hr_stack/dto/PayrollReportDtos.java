package com.hrstack.hr_stack.dto;

import java.math.BigDecimal;
import java.util.List;

public final class PayrollReportDtos {
    private PayrollReportDtos() {}

    public record SummaryTotals(
            int employeeCount,
            BigDecimal totalGross,
            BigDecimal totalDeductions,
            BigDecimal totalNet,
            BigDecimal averageNet
    ) {}

    public record DisbursementRow(
            String empId,
            String employeeName,
            BigDecimal grossSalary,
            BigDecimal deduction,
            BigDecimal netSalary
    ) {}

    public record DeductionRow(
            String empId,
            String employeeName,
            BigDecimal totalDeduction,
            BigDecimal percentOfGross
    ) {}

    public record PayrollReportResponse(
            int month,
            int year,
            SummaryTotals summary,
            List<DisbursementRow> disbursements,
            List<DeductionRow> deductions
    ) {}
}
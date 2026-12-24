package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.PayrollReportDtos.PayrollReportResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.SalarySlip;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.SalarySlipRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PayrollReportServiceTest {

    @Mock private SalarySlipRepository salarySlipRepository;
    @Mock private EmployeeRepository employeeRepository;

    @InjectMocks private PayrollReportService service;

    private final UUID ORG = UUID.randomUUID();
    private Employee admin;
    private Employee emp;

    @BeforeEach
    void setUp() {
        admin = new Employee();
        admin.setId(UUID.randomUUID());
        admin.setEmail("admin@test.local");
        admin.setRole("ADMIN");
        admin.setOrganizationId(ORG);

        emp = new Employee();
        emp.setId(UUID.randomUUID());
        emp.setEmpId("EMP001");
        emp.setFirstName("Jane");
        emp.setLastName("Doe");
        emp.setRole("EMPLOYEE");
        emp.setOrganizationId(ORG);
    }

    private static SalarySlip slip(String empId, String gross, String ded, String net) {
        SalarySlip s = new SalarySlip();
        s.setEmpId(empId);
        s.setMonth(1);
        s.setYear(2025);
        s.setGrossSalary(new BigDecimal(gross));
        s.setDeduction(new BigDecimal(ded));
        s.setNetSalary(new BigDecimal(net));
        return s;
    }

    @Test
    void emptyMonth_returnsZeroSummary() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(salarySlipRepository.findByOrganizationIdAndMonthAndYear(ORG, 1, 2025))
                .thenReturn(List.of());

        PayrollReportResponse res = service.buildReport("admin@test.local", 1, 2025);

        assertEquals(0, res.summary().employeeCount());
        assertEquals(new BigDecimal("0.00"), res.summary().totalGross());
        assertEquals(new BigDecimal("0.00"), res.summary().totalDeductions());
        assertEquals(new BigDecimal("0.00"), res.summary().totalNet());
        assertEquals(new BigDecimal("0.00"), res.summary().averageNet());
        assertTrue(res.disbursements().isEmpty());
        assertTrue(res.deductions().isEmpty());
    }

    @Test
    void totals_matchSumOfSlips() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(salarySlipRepository.findByOrganizationIdAndMonthAndYear(ORG, 1, 2025))
                .thenReturn(List.of(
                        slip("EMP001", "50000", "5000", "45000"),
                        slip("EMP002", "60000", "8000", "52000")
                ));
        when(employeeRepository.findByOrganizationIdAndRoleIgnoreCase(ORG, "EMPLOYEE"))
                .thenReturn(List.of(emp));
        when(employeeRepository.findByOrganizationIdAndRoleIgnoreCase(ORG, "ADMIN"))
                .thenReturn(List.of());

        PayrollReportResponse res = service.buildReport("admin@test.local", 1, 2025);

        assertEquals(2, res.summary().employeeCount());
        assertEquals(new BigDecimal("110000.00"), res.summary().totalGross());
        assertEquals(new BigDecimal("13000.00"), res.summary().totalDeductions());
        assertEquals(new BigDecimal("97000.00"), res.summary().totalNet());
        assertEquals(new BigDecimal("48500.00"), res.summary().averageNet());
        assertEquals(2, res.disbursements().size());
        assertEquals(2, res.deductions().size());
    }

    @Test
    void csv_containsExpectedRows() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(salarySlipRepository.findByOrganizationIdAndMonthAndYear(ORG, 1, 2025))
                .thenReturn(List.of(slip("EMP001", "50000", "5000", "45000")));
        when(employeeRepository.findByOrganizationIdAndRoleIgnoreCase(ORG, "EMPLOYEE"))
                .thenReturn(List.of(emp));
        when(employeeRepository.findByOrganizationIdAndRoleIgnoreCase(ORG, "ADMIN"))
                .thenReturn(List.of());

        String csv = service.exportDisbursementCsv("admin@test.local", 1, 2025);

        assertTrue(csv.contains("Employee ID,Employee Name,Gross Salary,Deductions,Net Salary"));
        assertTrue(csv.contains("EMP001,Jane Doe,50000,5000,45000"));
        assertTrue(csv.contains("TOTAL,1 employees"));
    }

    @Test
    void nonAdmin_isForbidden() {
        Employee e = new Employee();
        e.setEmail("emp@test.local");
        e.setRole("EMPLOYEE");
        e.setOrganizationId(ORG);
        when(employeeRepository.findByEmail("emp@test.local")).thenReturn(Optional.of(e));

        assertThrows(AccessDeniedException.class,
                () -> service.buildReport("emp@test.local", 1, 2025));
    }
}
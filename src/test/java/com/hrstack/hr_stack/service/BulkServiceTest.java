package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.BulkDtos.BulkInviteResult;
import com.hrstack.hr_stack.dto.BulkDtos.BulkSalaryResult;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.SalarySlip;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BulkServiceTest {

    @Mock private EmployeeRepository employeeRepository;
    @Mock private InvitationRepository invitationRepository;
    @Mock private SalarySlipRepository salarySlipRepository;
    @Mock private SalaryStructureRepository salaryStructureRepository;
    @Mock private InvitationService invitationService;
    @Mock private SalaryCalculationService salaryCalculationService;
    @Mock private OrganizationAuditService auditService;

    @InjectMocks private BulkService bulkService;

    private final UUID ORG = UUID.randomUUID();
    private final UUID ADMIN_ID = UUID.randomUUID();
    private Employee admin;
    private Employee emp;

    @BeforeEach
    void setUp() {
        admin = new Employee();
        admin.setId(ADMIN_ID);
        admin.setEmail("admin@test.local");
        admin.setRole("ADMIN");
        admin.setOrganizationId(ORG);

        emp = new Employee();
        emp.setId(UUID.randomUUID());
        emp.setEmpId("EMP001");
        emp.setRole("EMPLOYEE");
        emp.setStatus("ACTIVE");
        emp.setOrganizationId(ORG);
    }

    @Test
    void validate_ok() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(employeeRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(invitationRepository.existsLiveByEmail(anyString(), anyLong())).thenReturn(false);

        String csv = "firstName,lastName,email\nJane,Doe,jane@test.com\nJohn,Smith,john@test.com\n";
        BulkInviteResult res = bulkService.bulkInviteEmployees("admin@test.local",
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertEquals(2, res.valid());
        assertEquals(0, res.invalid());
    }

    @Test
    void validate_badHeader_throws() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        String csv = "foo,bar,baz\n1,2,3\n";
        assertThrows(BadRequestException.class, () ->
                bulkService.bulkInviteEmployees("admin@test.local",
                        new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void validate_duplicateEmail_skipped() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(employeeRepository.existsByEmailIgnoreCase("jane@test.com")).thenReturn(true);
        when(employeeRepository.existsByEmailIgnoreCase("john@test.com")).thenReturn(false);
        when(invitationRepository.existsLiveByEmail(anyString(), anyLong())).thenReturn(false);

        String csv = "firstName,lastName,email\nJane,Doe,jane@test.com\nJohn,Smith,john@test.com\n";
        BulkInviteResult res = bulkService.bulkInviteEmployees("admin@test.local",
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertEquals(1, res.valid());
        assertEquals(1, res.invalid());
    }

    @Test
    void import_sendsInvitesForValidRows() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(employeeRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(invitationRepository.existsLiveByEmail(anyString(), anyLong())).thenReturn(false);

        String csv = "firstName,lastName,email\nJane,Doe,jane@test.com\n";
        bulkService.bulkInviteEmployeesImport("admin@test.local",
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        verify(invitationService).inviteEmployee(eq(ORG), any(), eq(ADMIN_ID));
    }

    @Test
    void bulkSalary_skipsEmployeesWithoutStructure_andGenerates() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(employeeRepository.findByOrganizationIdAndRoleIgnoreCaseAndStatusIgnoreCase(
                ORG, "EMPLOYEE", "ACTIVE")).thenReturn(List.of(emp));

        // no structure → skipped
        when(salaryStructureRepository.findByEmpIdAndOrganizationId("EMP001", ORG))
                .thenReturn(Optional.empty());

        BulkSalaryResult res = bulkService.bulkGenerateSalary("admin@test.local", 1, 2025);

        assertEquals(1, res.totalCandidates());
        assertEquals(0, res.generated());
        assertEquals(1, res.skipped());
        assertEquals("No salary structure", res.skippedList().get(0).reason());
        verify(salaryCalculationService, never()).generateSalary(anyString(), anyInt(), anyInt());
    }

    @Test
    void bulkSalary_generatesWhenStructurePresent() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(employeeRepository.findByOrganizationIdAndRoleIgnoreCaseAndStatusIgnoreCase(
                ORG, "EMPLOYEE", "ACTIVE")).thenReturn(List.of(emp));
        when(salaryStructureRepository.findByEmpIdAndOrganizationId("EMP001", ORG))
                .thenReturn(Optional.of(new com.hrstack.hr_stack.entity.SalaryStructure()));
        when(salarySlipRepository.findByEmpIdAndMonthAndYear("EMP001", 1, 2025))
                .thenReturn(Optional.empty());
        when(salaryCalculationService.generateSalary("EMP001", 1, 2025))
                .thenReturn(new SalarySlip());

        BulkSalaryResult res = bulkService.bulkGenerateSalary("admin@test.local", 1, 2025);

        assertEquals(1, res.generated());
        assertEquals(0, res.skipped());
    }
    //end
}
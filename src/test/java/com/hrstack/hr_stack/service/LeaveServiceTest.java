package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.LeaveDtos.ApplyLeaveRequest;
import com.hrstack.hr_stack.entity.*;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeaveServiceTest {

    @Mock private LeaveTypeRepository typeRepo;
    @Mock private LeaveBalanceRepository balanceRepo;
    @Mock private LeaveRequestRepository requestRepo;
    @Mock private EmployeeRepository employeeRepo;
    @Mock private OrganizationAuditService auditService;
    @Mock private InAppNotificationService notificationService;

    @InjectMocks private LeaveService service;

    private final UUID ORG = UUID.randomUUID();
    private final UUID USER = UUID.randomUUID();
    private Employee employee;
    private LeaveType casual;

    @BeforeEach
    void setUp() {
        employee = new Employee();
        employee.setId(USER);
        employee.setEmpId("EMP001");
        employee.setEmail("emp@test.local");
        employee.setRole("EMPLOYEE");
        employee.setOrganizationId(ORG);
        employee.setFirstName("Emp");
        employee.setLastName("One");

        casual = new LeaveType();
        casual.setCode("CASUAL");
        casual.setName("Casual Leave");
        casual.setDefaultAnnualDays(12);
        casual.setPaid(true);
    }

    @Test
    void apply_rejectsOverlap() {
        when(employeeRepo.findByEmail("emp@test.local")).thenReturn(Optional.of(employee));
        when(typeRepo.findById("CASUAL")).thenReturn(Optional.of(casual));
        when(requestRepo.existsByEmpIdAndStatusInAndFromDateLessThanEqualAndToDateGreaterThanEqual(
                eq("EMP001"), anyList(), any(), any())).thenReturn(true);

        assertThrows(BadRequestException.class, () -> service.apply("emp@test.local",
                new ApplyLeaveRequest("CASUAL",
                        LocalDate.now().plusDays(1), LocalDate.now().plusDays(2), "reason")));
    }

    @Test
    void apply_rejectsInsufficientBalance() {
        when(employeeRepo.findByEmail("emp@test.local")).thenReturn(Optional.of(employee));
        when(typeRepo.findById("CASUAL")).thenReturn(Optional.of(casual));
        when(requestRepo.existsByEmpIdAndStatusInAndFromDateLessThanEqualAndToDateGreaterThanEqual(
                eq("EMP001"), anyList(), any(), any())).thenReturn(false);
        LeaveBalance b = new LeaveBalance();
        b.setAllocated(12); b.setUsed(12);
        when(balanceRepo.findByEmployeeIdAndYearAndLeaveType(eq(USER), anyInt(), eq("CASUAL")))
                .thenReturn(Optional.of(b));

        assertThrows(BadRequestException.class, () -> service.apply("emp@test.local",
                new ApplyLeaveRequest("CASUAL",
                        LocalDate.now().plusDays(1), LocalDate.now().plusDays(2), "reason")));
    }

    @Test
    void apply_succeeds_andNotifiesAdmins() {
        when(employeeRepo.findByEmail("emp@test.local")).thenReturn(Optional.of(employee));
        when(typeRepo.findById("CASUAL")).thenReturn(Optional.of(casual));
        when(requestRepo.existsByEmpIdAndStatusInAndFromDateLessThanEqualAndToDateGreaterThanEqual(
                eq("EMP001"), anyList(), any(), any())).thenReturn(false);
        LeaveBalance b = new LeaveBalance();
        b.setAllocated(12); b.setUsed(0);
        when(balanceRepo.findByEmployeeIdAndYearAndLeaveType(eq(USER), anyInt(), eq("CASUAL")))
                .thenReturn(Optional.of(b));
        when(requestRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        Employee admin = new Employee();
        admin.setId(UUID.randomUUID());
        admin.setRole("ADMIN"); admin.setOrganizationId(ORG);
        when(employeeRepo.findByOrganizationIdAndRoleIgnoreCase(ORG, "ADMIN"))
                .thenReturn(List.of(admin));

        var res = service.apply("emp@test.local", new ApplyLeaveRequest(
                "CASUAL", LocalDate.now().plusDays(1), LocalDate.now().plusDays(3), "vacation"));

        assertEquals("PENDING", res.status());
        assertEquals(3, res.days());
        verify(notificationService).createNotification(eq(admin.getId()), eq("LEAVE"), anyString());
    }

    @Test
    void approve_incrementsUsed() {
        UUID reqId = UUID.randomUUID();
        LeaveRequest r = new LeaveRequest();
        r.setId(reqId); r.setOrganizationId(ORG); r.setEmpId("EMP001");
        r.setLeaveType("CASUAL");
        r.setFromDate(LocalDate.now().plusDays(1));
        r.setToDate(LocalDate.now().plusDays(3));
        r.setDays(3); r.setStatus("PENDING");

        Employee admin = new Employee();
        admin.setId(UUID.randomUUID()); admin.setEmail("admin@test.local");
        admin.setRole("ADMIN"); admin.setOrganizationId(ORG);

        LeaveBalance b = new LeaveBalance();
        b.setAllocated(12); b.setUsed(0);

        when(employeeRepo.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(requestRepo.findByIdAndOrganizationId(reqId, ORG)).thenReturn(Optional.of(r));
        when(typeRepo.findById("CASUAL")).thenReturn(Optional.of(casual));
        when(employeeRepo.findByEmpId("EMP001")).thenReturn(Optional.of(employee));
        when(balanceRepo.findByEmployeeIdAndYearAndLeaveType(eq(USER), anyInt(), eq("CASUAL")))
                .thenReturn(Optional.of(b));
        when(balanceRepo.save(any(LeaveBalance.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        service.approve("admin@test.local", reqId, null);

        assertEquals(3, b.getUsed());
        verify(auditService).log(eq(ORG), eq(admin.getId()), eq("LEAVE_APPROVED"), anyString());
    }

    @Test
    void reject_doesNotTouchBalance() {
        UUID reqId = UUID.randomUUID();
        LeaveRequest r = new LeaveRequest();
        r.setId(reqId); r.setOrganizationId(ORG); r.setEmpId("EMP001");
        r.setLeaveType("CASUAL"); r.setFromDate(LocalDate.now()); r.setToDate(LocalDate.now());
        r.setDays(1); r.setStatus("PENDING");

        Employee admin = new Employee();
        admin.setId(UUID.randomUUID()); admin.setEmail("admin@test.local");
        admin.setRole("ADMIN"); admin.setOrganizationId(ORG);

        when(employeeRepo.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(requestRepo.findByIdAndOrganizationId(reqId, ORG)).thenReturn(Optional.of(r));
        when(requestRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(employeeRepo.findByEmpId("EMP001")).thenReturn(Optional.of(employee));

        var res = service.reject("admin@test.local", reqId, null);
        assertEquals("REJECTED", res.status());
        verify(balanceRepo, never()).save(any());
    }
}
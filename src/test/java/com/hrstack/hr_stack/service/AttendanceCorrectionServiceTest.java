package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.AttendanceCorrectionDtos.*;
import com.hrstack.hr_stack.entity.Attendance;
import com.hrstack.hr_stack.entity.AttendanceCorrectionRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.AttendanceCorrectionRequestRepository;
import com.hrstack.hr_stack.repository.AttendanceRepository;
import com.hrstack.hr_stack.repository.EmployeeRepository;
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
class AttendanceCorrectionServiceTest {

    @Mock private AttendanceCorrectionRequestRepository correctionRepository;
    @Mock private AttendanceRepository attendanceRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private OrganizationAuditService auditService;
    @Mock private InAppNotificationService notificationService;
    @Mock private MinioStorageService storageService;

    @InjectMocks private AttendanceCorrectionService service;

    private static final UUID ORG = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID EMP_ID_UUID = UUID.randomUUID();
    private static final String EMP_ID = "EMP001";
    private static final String EMP_EMAIL = "emp@test.local";
    private static final String ADMIN_EMAIL = "admin@test.local";

    private Employee admin;
    private Employee employee;

    @BeforeEach
    void setUp() {
        admin = new Employee();
        admin.setId(ADMIN_ID);
        admin.setEmail(ADMIN_EMAIL);
        admin.setRole("ADMIN");
        admin.setOrganizationId(ORG);

        employee = new Employee();
        employee.setId(EMP_ID_UUID);
        employee.setEmpId(EMP_ID);
        employee.setEmail(EMP_EMAIL);
        employee.setRole("EMPLOYEE");
        employee.setOrganizationId(ORG);
        employee.setFirstName("Emp");
        employee.setLastName("One");
    }

    @Test
    void submit_savesPending_andCapturesCurrentStatus() {
        when(employeeRepository.findByEmail(EMP_EMAIL)).thenReturn(Optional.of(employee));
        when(correctionRepository.existsByEmpIdAndAttendanceDateAndStatus(eq(EMP_ID), any(), eq("PENDING")))
                .thenReturn(false);
        when(attendanceRepository.findByEmpId(EMP_ID)).thenReturn(List.of());
        when(correctionRepository.save(any(AttendanceCorrectionRequest.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LocalDate date = LocalDate.now().minusDays(1);
        CorrectionResponse res = service.submit(EMP_EMAIL,
                new CreateCorrectionRequest(date, "PRESENT", "I was present", null));

        assertEquals("PENDING", res.status());
        assertEquals("ABSENT", res.currentStatus());
        assertEquals("PRESENT", res.requestedStatus());
        assertEquals(EMP_ID, res.empId());
    }

    @Test
    void submit_blocksDuplicatePending() {
        when(employeeRepository.findByEmail(EMP_EMAIL)).thenReturn(Optional.of(employee));
        when(correctionRepository.existsByEmpIdAndAttendanceDateAndStatus(eq(EMP_ID), any(), eq("PENDING")))
                .thenReturn(true);

        assertThrows(BadRequestException.class, () ->
                service.submit(EMP_EMAIL, new CreateCorrectionRequest(
                        LocalDate.now().minusDays(1), "PRESENT", "reason", null)));
    }

    @Test
    void submit_rejectsFutureDate() {
        when(employeeRepository.findByEmail(EMP_EMAIL)).thenReturn(Optional.of(employee));

        assertThrows(BadRequestException.class, () ->
                service.submit(EMP_EMAIL, new CreateCorrectionRequest(
                        LocalDate.now().plusDays(1), "PRESENT", "reason", null)));
    }

    @Test
    void submit_rejectsWhenStatusUnchanged() {
        when(employeeRepository.findByEmail(EMP_EMAIL)).thenReturn(Optional.of(employee));
        when(correctionRepository.existsByEmpIdAndAttendanceDateAndStatus(eq(EMP_ID), any(), eq("PENDING")))
                .thenReturn(false);

        // no attendance row → current status is ABSENT; requesting ABSENT is a no-op
        when(attendanceRepository.findByEmpId(EMP_ID)).thenReturn(List.of());

        assertThrows(BadRequestException.class, () ->
                service.submit(EMP_EMAIL, new CreateCorrectionRequest(
                        LocalDate.now().minusDays(1), "ABSENT", "reason", null)));
    }

    @Test
    void approve_updatesAttendance_andNotifies() {
        UUID corrId = UUID.randomUUID();
        LocalDate date = LocalDate.now().minusDays(2);

        AttendanceCorrectionRequest r = new AttendanceCorrectionRequest();
        r.setId(corrId);
        r.setOrganizationId(ORG);
        r.setEmpId(EMP_ID);
        r.setAttendanceDate(date);
        r.setCurrentStatus("ABSENT");
        r.setRequestedStatus("PRESENT");
        r.setStatus("PENDING");

        when(employeeRepository.findByEmail(ADMIN_EMAIL)).thenReturn(Optional.of(admin));
        when(correctionRepository.findByIdAndOrganizationId(corrId, ORG))
                .thenReturn(Optional.of(r));
        when(employeeRepository.findByEmpId(EMP_ID)).thenReturn(Optional.of(employee));
        when(attendanceRepository.findByEmpId(EMP_ID)).thenReturn(List.of());
        when(attendanceRepository.save(any(Attendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(correctionRepository.save(any(AttendanceCorrectionRequest.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CorrectionResponse res = service.approve(ADMIN_EMAIL, corrId, new ReviewCorrectionRequest("ok"));

        assertEquals("APPROVED", res.status());
        verify(attendanceRepository).save(any(Attendance.class));
        verify(auditService).log(eq(ORG), eq(ADMIN_ID), eq("ATTENDANCE_CORRECTION_APPROVED"), anyString());
        verify(notificationService).createNotification(eq(EMP_ID_UUID), eq("ATTENDANCE"), anyString());
    }

    @Test
    void reject_doesNotTouchAttendance() {
        UUID corrId = UUID.randomUUID();
        AttendanceCorrectionRequest r = new AttendanceCorrectionRequest();
        r.setId(corrId);
        r.setOrganizationId(ORG);
        r.setEmpId(EMP_ID);
        r.setAttendanceDate(LocalDate.now().minusDays(2));
        r.setCurrentStatus("ABSENT");
        r.setRequestedStatus("PRESENT");
        r.setStatus("PENDING");

        when(employeeRepository.findByEmail(ADMIN_EMAIL)).thenReturn(Optional.of(admin));
        when(correctionRepository.findByIdAndOrganizationId(corrId, ORG))
                .thenReturn(Optional.of(r));
        when(correctionRepository.save(any(AttendanceCorrectionRequest.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(employeeRepository.findByEmpId(EMP_ID)).thenReturn(Optional.of(employee));

        CorrectionResponse res = service.reject(ADMIN_EMAIL, corrId, new ReviewCorrectionRequest("no"));

        assertEquals("REJECTED", res.status());
        verify(attendanceRepository, never()).save(any());
        verify(auditService).log(eq(ORG), eq(ADMIN_ID), eq("ATTENDANCE_CORRECTION_REJECTED"), anyString());
    }

    @Test
    void approve_employeeCannotApprove() {
        when(employeeRepository.findByEmail(EMP_EMAIL)).thenReturn(Optional.of(employee));

        assertThrows(AccessDeniedException.class, () ->
                service.approve(EMP_EMAIL, UUID.randomUUID(), new ReviewCorrectionRequest("x")));
        verifyNoInteractions(correctionRepository);
    }

    @Test
    void approve_404_whenCorrectionBelongsToOtherOrg() {
        UUID corrId = UUID.randomUUID();
        when(employeeRepository.findByEmail(ADMIN_EMAIL)).thenReturn(Optional.of(admin));
        when(correctionRepository.findByIdAndOrganizationId(corrId, ORG))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                service.approve(ADMIN_EMAIL, corrId, new ReviewCorrectionRequest("x")));
    }
}
package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.HolidayDtos.HolidayRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Holiday;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.HolidayRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HolidayServiceTest {

    @Mock private HolidayRepository holidayRepository;
    @Mock private EmployeeRepository employeeRepository;

    @InjectMocks private HolidayService holidayService;

    private final UUID ORG = UUID.randomUUID();
    private final UUID USER = UUID.randomUUID();

    private Employee admin;
    private Employee employee;

    @BeforeEach
    void setUp() {
        admin = new Employee();
        admin.setId(USER);
        admin.setEmail("admin@test.local");
        admin.setRole("ADMIN");
        admin.setOrganizationId(ORG);

        employee = new Employee();
        employee.setId(UUID.randomUUID());
        employee.setEmail("emp@test.local");
        employee.setRole("EMPLOYEE");
        employee.setOrganizationId(ORG);
    }

    @Test
    void create_savesHoliday_whenAdmin() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(holidayRepository.existsByOrganizationIdAndHolidayDate(ORG, LocalDate.of(2026, 1, 26)))
                .thenReturn(false);
        when(holidayRepository.save(any(Holiday.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        HolidayRequest req = new HolidayRequest(LocalDate.of(2026, 1, 26), "Republic Day");
        var res = holidayService.create("admin@test.local", req);

        assertEquals("Republic Day", res.name());
        assertEquals(LocalDate.of(2026, 1, 26), res.holidayDate());
        assertEquals(ORG, res.organizationId());
    }

    @Test
    void create_rejectsDuplicateDate() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(holidayRepository.existsByOrganizationIdAndHolidayDate(ORG, LocalDate.of(2026, 1, 26)))
                .thenReturn(true);

        HolidayRequest req = new HolidayRequest(LocalDate.of(2026, 1, 26), "Republic Day");
        assertThrows(BadRequestException.class,
                () -> holidayService.create("admin@test.local", req));
    }

    @Test
    void create_rejectsNonAdmin() {
        when(employeeRepository.findByEmail("emp@test.local")).thenReturn(Optional.of(employee));
        HolidayRequest req = new HolidayRequest(LocalDate.of(2026, 1, 26), "Republic Day");
        assertThrows(AccessDeniedException.class,
                () -> holidayService.create("emp@test.local", req));
    }

    @Test
    void delete_404_whenHolidayBelongsToOtherOrg() {
        when(employeeRepository.findByEmail("admin@test.local")).thenReturn(Optional.of(admin));
        when(holidayRepository.findByIdAndOrganizationId(any(), any()))
                .thenReturn(Optional.empty());

        assertThrows(com.hrstack.hr_stack.exception.ResourceNotFoundException.class,
                () -> holidayService.delete("admin@test.local", UUID.randomUUID()));
    }

    @Test
    void isHoliday_true_whenRepositoryFindsIt() {
        when(holidayRepository.existsByOrganizationIdAndHolidayDate(ORG, LocalDate.of(2026, 1, 26)))
                .thenReturn(true);
        assertTrue(holidayService.isHoliday(ORG, LocalDate.of(2026, 1, 26)));
    }

    @Test
    void isHoliday_false_forNullInputs() {
        assertFalse(holidayService.isHoliday(null, LocalDate.of(2026, 1, 26)));
        assertFalse(holidayService.isHoliday(ORG, null));
    }
}
package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.AttendanceResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.entity.Attendance;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Otp;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.AttendanceRepository;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.OtpRepository;
import com.hrstack.hr_stack.util.SearchUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class AttendanceService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 50;

    private final AttendanceRepository attendanceRepository;
    private final EmployeeRepository employeeRepository;
    private final OtpRepository otpRepository;
    private final PasswordEncoder passwordEncoder;

    private final HolidayService holidayService;

    public AttendanceService(AttendanceRepository attendanceRepository,
                             EmployeeRepository employeeRepository,
                             OtpRepository otpRepository,
                             PasswordEncoder passwordEncoder,
                             HolidayService holidayService) {
        this.attendanceRepository = attendanceRepository;
        this.employeeRepository = employeeRepository;
        this.otpRepository = otpRepository;
        this.passwordEncoder = passwordEncoder;
        this.holidayService = holidayService;
    }

    /**
     * Mark attendance with an OTP.
     * TASK 080: the OTP lookup is org-scoped — an employee of company B cannot use
     * company A's OTP, because we only look at OTPs created for the caller's org.
     */
    public Attendance markAttendance(String email, String enteredOtp) {

        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        UUID orgId = employee.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException("No organization linked to this account");
        }

        // entered value doesn't match the latest OTP for this org → invalid.
        // Latest OTP for this org (org-scoped)
        Otp otp = otpRepository
                .findTopByOrganizationIdOrderByCreatedOnDesc(orgId)
                .orElseThrow(() -> new BadRequestException("Invalid OTP"));

        if (!passwordEncoder.matches(enteredOtp, otp.getOtp())) {
            throw new BadRequestException("Invalid OTP");
        }

        long currentTime = System.currentTimeMillis();

        if (currentTime > otp.getExpiredOn()) {
            throw new BadRequestException("OTP is expired");
        }

        LocalDate today = LocalDate.now();
        long startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long endOfDay = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();

        if (holidayService.isHoliday(orgId, today)) {
            throw new BadRequestException("Attendance cannot be marked on a holiday.");
        }

        if (attendanceRepository.existsByEmpIdAndMarkedOnBetween(
                employee.getEmpId(), startOfDay, endOfDay)) {
            throw new BadRequestException("Attendance already marked for today");
        }

        Attendance attendance = new Attendance();
        attendance.setEmpId(employee.getEmpId());
        attendance.setMarkedOn(currentTime);
        attendance.setStatus("PRESENT");
        attendance.setOrganizationId(orgId);
        attendance.setAttendanceDate(today);

        return attendanceRepository.save(attendance);
    }

    public PageResponse<AttendanceResponse> viewAttendance(
            String email,
            String scope,
            String search,
            Long from,
            Long to,
            int page,
            int size) {

        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        long safeFrom = from == null ? 0L : Math.max(from, 0L);
        long safeTo = to == null ? Long.MAX_VALUE : to;

        if (safeFrom > safeTo) {
            throw new BadRequestException("'from' must not be after 'to'");
        }

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE)
        );

        if ("MY".equalsIgnoreCase(scope)) {
            return PageResponse.from(
                    attendanceRepository.findMine(
                            employee.getEmpId(), safeFrom, safeTo, pageable));
        }

        if ("ALL".equalsIgnoreCase(scope)) {
            if (!"ADMIN".equalsIgnoreCase(employee.getRole())) {
                throw new AccessDeniedException("Access denied. You are not Admin");
            }
            UUID orgId = employee.getOrganizationId();
            if (orgId == null) {
                throw new BadRequestException("No organization linked to this account");
            }

            String term = search == null ? "" : search.trim();
            if (term.length() > MAX_SEARCH_LENGTH) {
                term = term.substring(0, MAX_SEARCH_LENGTH);
            }

            return PageResponse.from(
                    attendanceRepository.searchAllForOrg(
                            orgId, safeFrom, safeTo,
                            SearchUtils.toLikePattern(term),
                            pageable));
        }

        throw new BadRequestException("Invalid attendance scope. Use MY or ALL");
    }
}
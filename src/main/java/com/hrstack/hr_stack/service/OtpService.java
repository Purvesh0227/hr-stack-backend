package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.OtpResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Otp;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.OtpRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import java.time.ZoneId;

@Service
public class OtpService {

    private final OtpRepository otpRepository;
    private final NotificationService notificationService;
    private final InAppNotificationService inAppNotificationService;
    private final EmployeeRepository employeeRepository;
    private final SecureRandom secureRandom = new SecureRandom();
    private final PasswordEncoder passwordEncoder;
    private final HolidayService holidayService;

    public OtpService(
            OtpRepository otpRepository,
            NotificationService notificationService,
            InAppNotificationService inAppNotificationService,
            EmployeeRepository employeeRepository,
            PasswordEncoder passwordEncoder,
            HolidayService holidayService) {

        this.otpRepository = otpRepository;
        this.notificationService = notificationService;
        this.inAppNotificationService = inAppNotificationService;
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.holidayService = holidayService;
    }

    public OtpResponse createOtp(UUID adminId, Long requestedDate, String department) {

        long otpDate;
        if (requestedDate == null) {
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            otpDate = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        } else {
            otpDate = requestedDate;
        }

        Employee admin = employeeRepository.findById(adminId)
                .orElseThrow(() -> new BadRequestException("Admin not found"));

        UUID orgId = admin.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException("No organization linked to this account");
        }

        // TASK 090: attendance cannot be initiated on a holiday (or weekend)
        LocalDate otpLocalDate = Instant.ofEpochMilli(otpDate)
                .atZone(ZoneId.systemDefault())
                .toLocalDate();

        java.time.DayOfWeek dow = otpLocalDate.getDayOfWeek();
        if (dow == java.time.DayOfWeek.SATURDAY || dow == java.time.DayOfWeek.SUNDAY) {
            throw new BadRequestException(
                    "Attendance cannot be initiated on weekends (Saturday/Sunday).");
        }

        if (holidayService.isHoliday(orgId, otpLocalDate)) {
            throw new BadRequestException(
                    "Attendance cannot be initiated on a holiday.");
        }

        // TASK 080: cooldown is per org — company A's recent OTP does not block company B
        Optional<Otp> latestOtp = otpRepository
                .findTopByDateAndDepartmentAndOrganizationIdOrderByCreatedOnDesc(
                        otpDate, department, orgId);

        if (latestOtp.isPresent()) {
            long elapsedTime = System.currentTimeMillis() - latestOtp.get().getCreatedOn();
            long cooldownTime = 5 * 60 * 1000;
            if (elapsedTime < cooldownTime) {
                long remainingSeconds = (cooldownTime - elapsedTime) / 1000;
                throw new BadRequestException(
                        "OTP can be generated again after " + remainingSeconds + " seconds.");
            }
        }

        String otpValue = String.format("%06d", secureRandom.nextInt(1_000_000));
        long createdOn = System.currentTimeMillis();
        long expiredOn = createdOn + (5 * 60 * 1000);

        Otp otp = new Otp();
        otp.setOrganizationId(orgId);
        otp.setOtp(passwordEncoder.encode(otpValue));
        otp.setCreatedBy(adminId);
        otp.setCreatedOn(createdOn);
        otp.setExpiredOn(expiredOn);
        otp.setDate(otpDate);
        otp.setDepartment(department);

        Otp savedOtp = otpRepository.save(otp);

        // TASK 080: broadcast email only to this org's active employees
        notificationService.broadcastAttendanceOtp(otpValue, orgId);

        createAttendanceNotifications(orgId, department);

        return new OtpResponse(
                savedOtp.getCreatedOn(),
                savedOtp.getExpiredOn(),
                savedOtp.getDate(),
                savedOtp.getDepartment()
        );
    }

    private void createAttendanceNotifications(UUID orgId, String department) {
        // TASK 080: only ACTIVE EMPLOYEEs in the admin's org
        List<Employee> employees = employeeRepository
                .findByOrganizationIdAndRoleIgnoreCaseAndStatusIgnoreCase(
                        orgId, "EMPLOYEE", "ACTIVE");

        String message = "Attendance OTP has been generated for " + department
                + " department. Please check your email.";

        for (Employee employee : employees) {
            inAppNotificationService.createNotification(
                    employee.getId(),
                    "ATTENDANCE",
                    message
            );
        }
    }
}
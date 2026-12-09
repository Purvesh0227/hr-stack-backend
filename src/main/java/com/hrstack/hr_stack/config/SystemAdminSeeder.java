package com.hrstack.hr_stack.config;

import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.enums.EmployeeStatus;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.security.Roles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class SystemAdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SystemAdminSeeder.class);

    // Same rules as the Employee entity
    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PASSWORD = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#$%^&+=!.*_-]).{8,}$");
    private static final Pattern MOBILE = Pattern.compile("^[0-9]{10}$");
    private static final Pattern NO_SPACES = Pattern.compile("^\\S+$");

    private static final String SYSTEM_ADMIN_EMP_ID = "SYSADMIN_001";

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.system-admin.email:}")
    private String email;

    @Value("${app.system-admin.password:}")
    private String password;

    @Value("${app.system-admin.first-name:System}")
    private String firstName;

    @Value("${app.system-admin.last-name:Admin}")
    private String lastName;

    @Value("${app.system-admin.mobile:}")
    private String mobile;

    public SystemAdminSeeder(EmployeeRepository employeeRepository,
                             PasswordEncoder passwordEncoder) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {

        if (email == null || email.isBlank()) {
            log.info("System admin seed skipped: SYSTEM_ADMIN_EMAIL is not set.");
            return;
        }

        String cleanEmail = email.trim().toLowerCase();

        if (employeeRepository.existsByEmailIgnoreCase(cleanEmail)) {
            log.info("System admin seed skipped: account already exists.");
            return;
        }

        validateSettings(cleanEmail);

        long now = System.currentTimeMillis();

        Employee admin = new Employee();
        admin.setEmpId(SYSTEM_ADMIN_EMP_ID);
        admin.setFirstName(firstName.trim());
        admin.setLastName(lastName.trim());
        admin.setEmail(cleanEmail);
        admin.setMobile(mobile.trim());
        admin.setPassword(passwordEncoder.encode(password));
        admin.setRole(Roles.SYSTEM_ADMIN);
        admin.setStatus(EmployeeStatus.ACTIVE.name());
        admin.setTwoFactorEnabled(true);   // login OTP is always required for this role
        admin.setOrganizationId(null);     // system admin belongs to no company
        admin.setCreatedOn(now);
        admin.setUpdatedOn(now);

        employeeRepository.save(admin);
        log.info("System admin account created.");
    }

    private void validateSettings(String cleanEmail) {

        if (!EMAIL.matcher(cleanEmail).matches()) {
            throw new IllegalStateException("SYSTEM_ADMIN_EMAIL is not a valid email.");
        }
        if (password == null || !PASSWORD.matcher(password).matches()) {
            throw new IllegalStateException(
                    "SYSTEM_ADMIN_PASSWORD must be 8+ characters with upper, lower, digit and special character.");
        }
        if (mobile == null || !MOBILE.matcher(mobile.trim()).matches()) {
            throw new IllegalStateException("SYSTEM_ADMIN_MOBILE must be 10 digits.");
        }
        if (employeeRepository.existsByMobile(mobile.trim())) {
            throw new IllegalStateException("SYSTEM_ADMIN_MOBILE is already used by another user.");
        }
        if (!NO_SPACES.matcher(firstName.trim()).matches()
                || !NO_SPACES.matcher(lastName.trim()).matches()) {
            throw new IllegalStateException("System admin first/last name must not contain spaces.");
        }
    }
}
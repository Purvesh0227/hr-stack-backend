package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.*;
import com.hrstack.hr_stack.entity.Employee;
//import com.hrstack.hr_stack.security.JwtService;
import com.hrstack.hr_stack.service.EmployeeService;
import jakarta.validation.Valid;
import com.hrstack.hr_stack.exception.BadRequestException;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.hrstack.hr_stack.service.AuthService;
import com.hrstack.hr_stack.service.LoginOtpService;
import com.hrstack.hr_stack.security.LoginRateLimiter;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.Map;

import com.hrstack.hr_stack.security.Roles;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

import org.springframework.web.multipart.MultipartFile;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;


@RestController
@RequestMapping("/employee")
@Tag(name = "Employee")
@CrossOrigin(origins = "http://localhost:5173")
public class EmployeeController {

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private AuthService authService;

    @Autowired
    private LoginOtpService loginOtpService;

    @Autowired
    private LoginRateLimiter loginRateLimiter;


    // =========================================================
    // REGISTER EMPLOYEE
    // =========================================================

    @PostMapping(
            value = "/register",
            consumes = "multipart/form-data"
    )
    public ResponseEntity<?> registerEmployee(
            @Valid @ModelAttribute RegisterEmployeeRequest request) {

        try {

            Employee savedEmployee =
                    employeeService.registerEmployee(request);

            return ResponseEntity.ok(savedEmployee);

        } catch (RuntimeException e) {

            return ResponseEntity
                    .badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }


    // =========================================================
    // CREATE ADMIN
    // =========================================================

    @PostMapping("/createAdmin")
    public ResponseEntity<?> createAdmin(
            @Valid @RequestBody Employee employee) {

        try {

            Employee savedAdmin =
                    employeeService.createAdmin(employee);

            return ResponseEntity.ok(savedAdmin);

        } catch (RuntimeException e) {

            return ResponseEntity
                    .badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }


    // =========================================================
    // GET ALL EMPLOYEES
    // =========================================================

    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/allEmployees")
    public PageResponse<Employee> getAllEmployees(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "") String status,
            @RequestParam(required = false) Long from,
            @RequestParam(required = false) Long to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        return employeeService.getAllEmployees(search,status,from
                ,to,page, size);
    }


    // =========================================================
    // GET ALL ADMINS
    // =========================================================

    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/allAdmins")
    public PageResponse<Employee> getAllAdmins(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) Long from,
            @RequestParam(required = false) Long to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        return employeeService.getAllAdmins(search, from, to, page, size);
    }


    // =========================================================
    // GET ADMIN PROFILE
    // =========================================================

    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/adminProfile")
    public EmployeeProfileResponse getAdminProfile(
            @RequestParam String email) {

        return employeeService.getAdminProfile(email);
    }


    // =========================================================
    // LOGIN
    // =========================================================

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody LoginRequest request) {

        String key = request.getEmail() == null
                ? "" : request.getEmail().trim().toLowerCase();

        loginRateLimiter.checkAllowed(key);

        Employee employee;
        try {
            employee = employeeService.login(
                    request.getEmail(),
                    request.getPassword()
            );
        } catch (BadRequestException e) {
            loginRateLimiter.recordFailure(key);
            throw e;
        }
        loginRateLimiter.reset(key);

        boolean otpRequired = loginOtpService.isEnabled()
                && (Roles.isSystemAdmin(employee.getRole()) || employee.isTwoFactorEnabled());

        if (otpRequired) {
            return ResponseEntity.ok(loginOtpService.start(employee));
        }
        return ResponseEntity.ok(authService.issueLogin(employee));
    }

    // =========================================================
    // GET EMPLOYEE BY EMAIL
    // =========================================================

    @PreAuthorize("hasRole('ADMIN') or #email.equalsIgnoreCase(authentication.name)")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/email/{email}")
    public Employee getEmployeeByEmail(
            @PathVariable String email) {

        return employeeService.getEmployeeByEmail(email);
    }
    // =========================================================
    // GET EMPLOYEE BY UUID
    // =========================================================

    @PreAuthorize("hasRole('ADMIN') or @employeeSecurity.isSelf(#uuid, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{uuid}")
    public EmployeeProfileResponse getEmployeeById(
            @PathVariable UUID uuid) {

        return employeeService.getEmployeeById(uuid);
    }


    // =========================================================
    // UPDATE EMPLOYEE DETAILS
    // Existing API - JSON
    // =========================================================

    @PreAuthorize("hasRole('ADMIN') or @employeeSecurity.isSelf(#uuid, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @PutMapping(
            value = "/{uuid}",
            consumes = "application/json"
    )
    public ResponseEntity<Employee> updateEmployee(
            @PathVariable UUID uuid,
            @RequestBody Employee employee) {

        Employee updatedEmployee =
                employeeService.updateEmployee(
                        uuid,
                        employee
                );

        return ResponseEntity.ok(updatedEmployee);
    }

    // =========================================================
    // UPDATE PROFILE PHOTO
    // Same existing PUT /employee/{uuid} API
    // =========================================================

    @PreAuthorize("hasRole('ADMIN') or @employeeSecurity.isSelf(#uuid, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @PutMapping(
            value = "/{uuid}",
            consumes = "multipart/form-data"
    )
    public ResponseEntity<Employee> updateEmployeeWithPhoto(
            @PathVariable UUID uuid,

            @RequestPart(
                    value = "profilePhoto",
                    required = false
            )
            MultipartFile profilePhoto
    ) {

        Employee updatedEmployee =
                employeeService.updateEmployeeProfilePhoto(
                        uuid,
                        profilePhoto
                );

        return ResponseEntity.ok(updatedEmployee);
    }
    // =========================================================
    // DELETE EMPLOYEE
    // =========================================================

    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/{uuid}")
    public ResponseEntity<Map<String, String>> deleteEmployee(
            @PathVariable UUID uuid) {

        employeeService.deleteEmployee(uuid);

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "Employee deleted successfully"
                )
        );
    }


    // =========================================================
    // REQUEST DOCUMENTS
    // =========================================================

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{uuid}/request-documents")
    public ResponseEntity<Employee> requestDocuments(
            @PathVariable UUID uuid,
            Authentication authentication) {

        System.out.println(
                "===== REQUEST DOCUMENTS ====="
        );

        System.out.println(
                "AUTH USER = "
                        + authentication.getName()
        );

        System.out.println(
                "AUTHORITIES = "
                        + authentication.getAuthorities()
        );

        Employee employee =
                employeeService.requestDocuments(uuid);

        return ResponseEntity.ok(employee);
    }


    // =========================================================
    // ACTIVATE EMPLOYEE
    // =========================================================

    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{uuid}/activate")
    public ResponseEntity<Employee> activateEmployee(
            @PathVariable UUID uuid) {

        System.out.println("ACTIVATE CONTROLLER REACHED");

        Employee employee =
                employeeService.activateEmployee(uuid);

        return ResponseEntity.ok(employee);
    }


    @GetMapping("/two-factor")
    public ResponseEntity<?> getTwoFactorPreference() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || "anonymousUser".equals(authentication.getName())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Authentication required"));
        }

        boolean enabled = employeeService.getTwoFactorPreference(
                authentication.getName()
        );

        return ResponseEntity.ok(Map.of("twoFactorEnabled", enabled));
    }

    @PutMapping("/two-factor")
    public ResponseEntity<?> updateTwoFactorPreference(
            @RequestBody Map<String, Boolean> request
    ) {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || "anonymousUser".equals(authentication.getName())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Authentication required"));
        }

        Boolean enabled = request.get("enabled");

        if (enabled == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "The enabled field is required"));
        }

        boolean updated = employeeService.updateTwoFactorPreference(
                authentication.getName(),
                enabled
        );

        return ResponseEntity.ok(
                Map.of(
                        "twoFactorEnabled", updated,
                        "message", "Two-factor authentication preference updated"
                )
        );
    }



}
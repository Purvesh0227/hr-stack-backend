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

import com.hrstack.hr_stack.service.ProfileChangeService;
import com.hrstack.hr_stack.dto.ProfileChangeDtos.*;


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

    @Autowired
    private ProfileChangeService profileChangeService;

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
    @GetMapping("/{uuid:[0-9a-fA-F-]{36}}")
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

//    profile change request
    // Personal fields update (immediate)
    @PreAuthorize("isAuthenticated()")
    @PutMapping("/profile/personal")
    public ResponseEntity<Employee> updatePersonal(@RequestBody UpdatePersonalRequest req, Authentication auth) {
        return ResponseEntity.ok(profileChangeService.updatePersonalFields(auth.getName(), req));
    }

    // Request sensitive field change (goes to admin approval)
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/profile/change-request")
    public ResponseEntity<ChangeResponse> requestChange(@RequestBody RequestChangeRequest req, Authentication auth) {
        return ResponseEntity.ok(profileChangeService.submitChange(auth.getName(), req));
    }

    // Admin: list pending changes
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/profile/change-requests")
    public PageResponse<ChangeResponse> listChanges(
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication auth) {
        return profileChangeService.listForOrg(auth.getName(), status, search, page, size);
    }

    // Admin: pending count
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/profile/change-requests/pending-count")
    public ResponseEntity<PendingCountResponse> pendingCount(Authentication auth) {
        return ResponseEntity.ok(new PendingCountResponse(
                profileChangeService.pendingCount(auth.getName())));
    }

    // Admin: approve / reject
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/profile/change-requests/{id}/approve")
    public ResponseEntity<ChangeResponse> approve(@PathVariable UUID id, @RequestBody Map<String, String> body, Authentication auth) {
        return ResponseEntity.ok(profileChangeService.approve(auth.getName(), id, body.get("adminNote")));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/profile/change-requests/{id}/reject")
    public ResponseEntity<ChangeResponse> reject(@PathVariable UUID id, @RequestBody Map<String, String> body, Authentication auth) {
        return ResponseEntity.ok(profileChangeService.reject(auth.getName(), id, body.get("adminNote")));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/profile/change-requests/grouped")
    public java.util.List<java.util.Map<String, Object>> listGrouped(
            @RequestParam(defaultValue = "PENDING") String status,
            Authentication auth) {
        return profileChangeService.listGroupedForOrg(auth.getName(), status);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/profile/change-requests/emp/{empId}/approve")
    public ResponseEntity<?> approveAll(@PathVariable String empId,
                                        @RequestBody(required = false) Map<String, String> body,
                                        Authentication auth) {
        profileChangeService.approveAllForEmployee(
                auth.getName(), empId, body != null ? body.get("adminNote") : null);
        return ResponseEntity.ok(Map.of("message", "Approved"));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/profile/change-requests/emp/{empId}/reject")
    public ResponseEntity<?> rejectAll(@PathVariable String empId,
                                       @RequestBody(required = false) Map<String, String> body,
                                       Authentication auth) {
        profileChangeService.rejectAllForEmployee(
                auth.getName(), empId, body != null ? body.get("adminNote") : null);
        return ResponseEntity.ok(Map.of("message", "Rejected"));
    }


}
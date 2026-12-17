package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.InviteAdminRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Invitation;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.service.InvitationService;
import com.hrstack.hr_stack.service.OrganizationAuditService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/employee/invitation")   // was "/invitation/employee"
@Tag(name = "Employee Invitation")
@PreAuthorize("hasRole('ADMIN')")
public class EmployeeInvitationController {

    private final InvitationService invitationService;
    private final EmployeeRepository employeeRepository;
    private final OrganizationAuditService auditService;

    public EmployeeInvitationController(InvitationService invitationService,
                                        EmployeeRepository employeeRepository,
                                        OrganizationAuditService auditService) {
        this.invitationService = invitationService;
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
    }

    public record PendingInviteResponse(UUID id, String firstName, String lastName,
                                        String email, long createdOn, long expiresOn) {
        static PendingInviteResponse of(Invitation i) {
            return new PendingInviteResponse(i.getId(), i.getFirstName(), i.getLastName(),
                    i.getEmail(), i.getCreatedOn(), i.getExpiresOn());
        }
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> invite(@Valid @RequestBody InviteAdminRequest request,
                                                      Authentication authentication) {
        Employee admin = currentAdmin(authentication);
        invitationService.inviteEmployee(admin.getOrganizationId(), request, admin.getId());
        auditService.log(admin.getOrganizationId(), admin.getId(), "EMPLOYEE_INVITED", "Employee invitation sent");
        return ResponseEntity.ok(Map.of("message", "Invitation sent."));
    }

    @GetMapping("/pending")
    public ResponseEntity<List<PendingInviteResponse>> pending(Authentication authentication) {
        Employee admin = currentAdmin(authentication);
        List<PendingInviteResponse> list = invitationService
                .listPendingEmployees(admin.getOrganizationId())
                .stream().map(PendingInviteResponse::of).toList();
        return ResponseEntity.ok(list);
    }

    @PostMapping("/{id}/resend")
    public ResponseEntity<Map<String, String>> resend(@PathVariable UUID id, Authentication authentication) {
        Employee admin = currentAdmin(authentication);
        invitationService.resendEmployee(admin.getOrganizationId(), id, admin.getId());
        auditService.log(admin.getOrganizationId(), admin.getId(), "EMPLOYEE_INVITE_RESENT", "Employee invitation resent");
        return ResponseEntity.ok(Map.of("message", "Invitation resent. The old link no longer works."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> cancel(@PathVariable UUID id, Authentication authentication) {
        Employee admin = currentAdmin(authentication);
        invitationService.cancelEmployee(admin.getOrganizationId(), id);
        auditService.log(admin.getOrganizationId(), admin.getId(), "EMPLOYEE_INVITE_CANCELLED", "Employee invitation cancelled");
        return ResponseEntity.ok(Map.of("message", "Invitation cancelled."));
    }

    private Employee currentAdmin(Authentication authentication) {
        Employee admin = employeeRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("User not found"));
        if (admin.getOrganizationId() == null) {
            throw new AccessDeniedException("No organization linked to this account");
        }
        return admin;
    }

    // ---------- Admin invites by org admin ----------

    @PostMapping("/admin")
    public ResponseEntity<Map<String, String>> inviteAdmin(@Valid @RequestBody InviteAdminRequest request,
                                                           Authentication authentication) {
        Employee admin = currentAdmin(authentication);
        invitationService.inviteAdminByOrgAdmin(admin.getOrganizationId(), request, admin.getId());
        auditService.log(admin.getOrganizationId(), admin.getId(), "ADMIN_INVITED", "Admin invitation sent");
        return ResponseEntity.ok(Map.of("message", "Admin invitation sent."));
    }

    @GetMapping("/admin/pending")
    public ResponseEntity<List<PendingInviteResponse>> pendingAdmins(Authentication authentication) {
        Employee admin = currentAdmin(authentication);
        List<PendingInviteResponse> list = invitationService
                .listPendingAdmins(admin.getOrganizationId())
                .stream().map(PendingInviteResponse::of).toList();
        return ResponseEntity.ok(list);
    }

    @PostMapping("/admin/{id}/resend")
    public ResponseEntity<Map<String, String>> resendAdmin(@PathVariable UUID id, Authentication authentication) {
        Employee admin = currentAdmin(authentication);
        invitationService.resendAdmin(admin.getOrganizationId(), id, admin.getId());
        auditService.log(admin.getOrganizationId(), admin.getId(), "ADMIN_INVITE_RESENT", "Admin invitation resent");
        return ResponseEntity.ok(Map.of("message", "Admin invitation resent. The old link no longer works."));
    }

    @DeleteMapping("/admin/{id}")
    public ResponseEntity<Map<String, String>> cancelAdmin(@PathVariable UUID id, Authentication authentication) {
        Employee admin = currentAdmin(authentication);
        invitationService.cancelAdmin(admin.getOrganizationId(), id);
        auditService.log(admin.getOrganizationId(), admin.getId(), "ADMIN_INVITE_CANCELLED", "Admin invitation cancelled");
        return ResponseEntity.ok(Map.of("message", "Admin invitation cancelled."));
    }
}
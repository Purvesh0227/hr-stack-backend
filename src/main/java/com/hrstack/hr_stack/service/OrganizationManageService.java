package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.InviteAdminRequest;
import com.hrstack.hr_stack.dto.OrganizationAuditItem;
import com.hrstack.hr_stack.event.InvitationCreatedEvent;

import com.hrstack.hr_stack.dto.OrganizationDetailResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.entity.OrganizationDocument;
import com.hrstack.hr_stack.enums.OrganizationStatus;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.InvitationRepository;
import com.hrstack.hr_stack.repository.OrganizationAuditLogRepository;
import com.hrstack.hr_stack.repository.OrganizationDocumentRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.Roles;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Company detail, approve / reject / suspend / activate, code regeneration, admin invite. */
@Service
public class OrganizationManageService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    private static final int CODE_MAX_ATTEMPTS = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrganizationRepository organizationRepository;
    private final OrganizationDocumentRepository documentRepository;
    private final OrganizationAuditLogRepository auditLogRepository;
    private final EmployeeRepository employeeRepository;
    private final InvitationRepository invitationRepository;
    private final InvitationService invitationService;
    private final OrganizationAuditService auditService;

    public OrganizationManageService(OrganizationRepository organizationRepository,
                                     OrganizationDocumentRepository documentRepository,
                                     OrganizationAuditLogRepository auditLogRepository,
                                     EmployeeRepository employeeRepository,
                                     InvitationRepository invitationRepository,
                                     InvitationService invitationService,
                                     OrganizationAuditService auditService) {
        this.organizationRepository = organizationRepository;
        this.documentRepository = documentRepository;
        this.auditLogRepository = auditLogRepository;
        this.employeeRepository = employeeRepository;
        this.invitationRepository = invitationRepository;
        this.invitationService = invitationService;
        this.auditService = auditService;
    }

    // ================= READ =================

    public OrganizationDetailResponse getDetail(UUID orgId) {
        Organization org = requireOrganization(orgId);

        List<OrganizationDetailResponse.DocumentView> documents =
                documentRepository.findByOrganizationId(orgId).stream()
                        .map(d -> new OrganizationDetailResponse.DocumentView(
                                d.getDocType(),
                                maskNumber(d.getDocNumber()),
                                d.getStatus(),
                                d.getRemark(),
                                d.getUploadedOn(),
                                d.getVerifiedOn()))
                        .toList();

        List<OrganizationDetailResponse.AdminView> admins =
                employeeRepository.findByOrganizationIdAndRoleIgnoreCase(orgId, Roles.ADMIN).stream()
                        .map(e -> new OrganizationDetailResponse.AdminView(
                                e.getId(),
                                e.getEmpId(),
                                e.getFirstName(),
                                e.getLastName(),
                                e.getEmail(),
                                e.getStatus()))
                        .toList();

        long employees = employeeRepository.countByOrganizationIdAndRoleIgnoreCase(orgId, Roles.EMPLOYEE);

        return new OrganizationDetailResponse(
                org.getId(),
                org.getName(),
                org.getOrgCode(),
                org.getStatus(),
                org.getSource(),
                org.getRejectionReason(),
                org.getSuspendReason(),
                org.getApprovedOn(),
                org.getCreatedOn(),
                employees,
                documents,
                admins);
    }

    @Transactional(readOnly = true)
    public List<OrganizationAuditItem> getAuditLog(UUID orgId) {
        requireOrganization(orgId);
        return auditLogRepository.findTop50ByOrganizationIdOrderByCreatedOnDesc(orgId).stream()
                .map(e -> new OrganizationAuditItem(
                        e.getAction(), e.getDetails(), e.getCreatedOn(), e.getActorId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public UUID actorId(String email) {
        return employeeRepository.findByEmail(email)
                .map(Employee::getId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    // Actions

    /** Pending -> Active. A self-registered company needs both documents verified first. */
    @Transactional
    public OrganizationDetailResponse approve(UUID orgId, UUID actorId) {
        Organization org = requireOrganization(orgId);
        requireStatus(org, OrganizationStatus.PENDING_APPROVAL,
                "Only a pending company can be approved.");

        if ("SELF_REGISTERED".equals(org.getSource()) && !allDocumentsVerified(orgId)) {
            throw new BadRequestException(
                    "Verify both Udyam and Shop Act documents before approving.");
        }

        long now = System.currentTimeMillis();
        org.setStatus(OrganizationStatus.ACTIVE.name());
        org.setApprovedBy(actorId);
        org.setApprovedOn(now);
        org.setRejectionReason(null);
        org.setUpdatedOn(now);
        organizationRepository.save(org);

        auditService.log(orgId, actorId, "APPROVED", "Company approved");

        // TASK 079: self-registered org -> auto-invite the owner as ADMIN
        if (org.getOwnerEmail() != null && !org.getOwnerEmail().isBlank()) {
            inviteOwnerForSelfRegistered(org, actorId);
        }

        return getDetail(orgId);
    }

    // Helper placed next to approve(...)
    private void inviteOwnerForSelfRegistered(Organization org, UUID actorId) {
        invitationService.createAdminInvitation(
                org,
                org.getOwnerFirstName() != null ? org.getOwnerFirstName() : "",
                org.getOwnerLastName()  != null ? org.getOwnerLastName()  : "",
                org.getOwnerEmail(),
                actorId);
        auditService.log(org.getId(), actorId, "OWNER_INVITED",
                "Owner invitation sent to " + org.getOwnerEmail());
    }

    /** Pending -> Rejected, with a reason shown to the owner. */
    @Transactional
    public OrganizationDetailResponse reject(UUID orgId, String reason, UUID actorId) {
        Organization org = requireOrganization(orgId);
        requireStatus(org, OrganizationStatus.PENDING_APPROVAL,
                "Only a pending company can be rejected.");

        org.setStatus(OrganizationStatus.REJECTED.name());
        org.setRejectionReason(reason);
        org.setUpdatedOn(System.currentTimeMillis());
        organizationRepository.save(org);

        auditService.log(orgId, actorId, "REJECTED", reason);
        return getDetail(orgId);
    }

    /** Active -> Suspended. Every user of the company is blocked on their next request. */
    @Transactional
    public OrganizationDetailResponse suspend(UUID orgId, String reason, UUID actorId) {
        Organization org = requireOrganization(orgId);
        requireStatus(org, OrganizationStatus.ACTIVE,
                "Only an active company can be suspended.");

        org.setStatus(OrganizationStatus.SUSPENDED.name());
        org.setSuspendReason(reason);
        org.setUpdatedOn(System.currentTimeMillis());
        organizationRepository.save(org);

        auditService.log(orgId, actorId, "SUSPENDED", reason);
        return getDetail(orgId);
    }

    /** Suspended -> Active. */
    @Transactional
    public OrganizationDetailResponse activate(UUID orgId, UUID actorId) {
        Organization org = requireOrganization(orgId);
        requireStatus(org, OrganizationStatus.SUSPENDED,
                "Only a suspended company can be activated.");

        org.setStatus(OrganizationStatus.ACTIVE.name());
        org.setSuspendReason(null);
        org.setUpdatedOn(System.currentTimeMillis());
        organizationRepository.save(org);

        auditService.log(orgId, actorId, "ACTIVATED", "Company activated");
        return getDetail(orgId);
    }

    /** New company code. Old employee ids keep their old code, so the new code must not match any of them. */
    @Transactional
    public OrganizationDetailResponse regenerateCode(UUID orgId, UUID actorId) {
        Organization org = requireOrganization(orgId);
        String oldCode = org.getOrgCode();
        String newCode = generateUniqueCode();

        org.setOrgCode(newCode);
        org.setUpdatedOn(System.currentTimeMillis());
        organizationRepository.save(org);

        auditService.log(orgId, actorId, "CODE_REGENERATED", oldCode + " -> " + newCode);
        return getDetail(orgId);
    }

    /** Sends a new admin invitation for an active or pending company. */
    @Transactional
    public OrganizationDetailResponse inviteAdmin(UUID orgId, InviteAdminRequest request, UUID actorId) {
        Organization org = requireOrganization(orgId);

        boolean available = OrganizationStatus.ACTIVE.name().equals(org.getStatus())
                || OrganizationStatus.PENDING_APPROVAL.name().equals(org.getStatus());
        if (!available) {
            throw new BadRequestException("Admins can only be invited for an active or pending company.");
        }

        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("A user with this email already exists.");
        }
        if (invitationRepository.existsLiveByEmail(email, System.currentTimeMillis())) {
            throw new BadRequestException("This email already has a pending invitation.");
        }

        invitationService.createAdminInvitation(
                org,
                request.firstName().trim(),
                request.lastName().trim(),
                email,
                actorId);

        auditService.log(orgId, actorId, "ADMIN_INVITED", "Admin invitation sent");
        return getDetail(orgId);
    }

    // ================= HELPERS =================

    private Organization requireOrganization(UUID orgId) {
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
    }

    private void requireStatus(Organization org, OrganizationStatus expected, String message) {
        if (!expected.name().equals(org.getStatus())) {
            throw new BadRequestException(message);
        }
    }

    private boolean allDocumentsVerified(UUID orgId) {
        Set<String> verified = documentRepository.findByOrganizationId(orgId).stream()
                .filter(d -> "VERIFIED".equals(d.getStatus()))
                .map(OrganizationDocument::getDocType)
                .collect(Collectors.toSet());
        return verified.containsAll(OrganizationDocumentService.DOC_TYPES);
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < CODE_MAX_ATTEMPTS; attempt++) {
            String code = randomCode();
            if (!organizationRepository.existsByOrgCode(code)
                    && !employeeRepository.existsByEmpIdStartingWith(code + "_")) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique company code");
    }

    private String randomCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }

    /** Shows only the last 4 characters of a document number. */
    private static String maskNumber(String number) {
        if (number == null) return "";
        if (number.length() <= 4) return "****";
        return "*".repeat(number.length() - 4) + number.substring(number.length() - 4);
    }
}
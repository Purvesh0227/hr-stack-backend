package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.CreateOrganizationRequest;
import com.hrstack.hr_stack.dto.OrganizationListItem;
import com.hrstack.hr_stack.dto.OrganizationMeResponse;
import com.hrstack.hr_stack.dto.OrganizationStatsResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.dto.RenameOrganizationRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.enums.OrganizationStatus;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.InvitationRepository;
import com.hrstack.hr_stack.repository.OrganizationDocumentRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.Roles;
import com.hrstack.hr_stack.util.SearchUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrganizationService {

    // No 0/O/1/I so codes are easy to read out loud
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    private static final int CODE_MAX_ATTEMPTS = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int REQUIRED_DOCUMENTS = 2;   // Udyam + Shop Act

    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmployeeRepository employeeRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationDocumentRepository documentRepository;
    private final InvitationRepository invitationRepository;
    private final InvitationService invitationService;
    private final OrganizationAuditService auditService;
    private final MinioStorageService minioStorageService;

    @Value("${s3.permanent-bucket}")
    private String permanentBucket;

    public OrganizationService(EmployeeRepository employeeRepository,
                               OrganizationRepository organizationRepository,
                               OrganizationDocumentRepository documentRepository,
                               InvitationRepository invitationRepository,
                               InvitationService invitationService,
                               OrganizationAuditService auditService,
                               MinioStorageService minioStorageService) {
        this.employeeRepository = employeeRepository;
        this.organizationRepository = organizationRepository;
        this.documentRepository = documentRepository;
        this.invitationRepository = invitationRepository;
        this.invitationService = invitationService;
        this.auditService = auditService;
        this.minioStorageService = minioStorageService;
    }

    /** Company of the logged-in user. System admin has none (404). */
    @Transactional(readOnly = true)
    public OrganizationMeResponse getMyOrganization(String email) {

        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (employee.getOrganizationId() == null) {
            throw new ResourceNotFoundException("No organization linked to this account");
        }

        Organization org = organizationRepository.findById(employee.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        return toMeResponse(org);
    }

    /** Company admin renames their own company. System admin / employees are rejected. */
    @Transactional
    public OrganizationMeResponse renameMyOrganization(String email, RenameOrganizationRequest request) {

        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!Roles.ADMIN.equalsIgnoreCase(employee.getRole())) {
            throw new AccessDeniedException("Only a company admin can rename the company.");
        }

        if (employee.getOrganizationId() == null) {
            throw new BadRequestException("No organization linked to this account");
        }

        Organization org = organizationRepository.findById(employee.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        String newName = request.name().trim();
        String oldName = org.getName();

        if (newName.equals(oldName)) {
            return toMeResponse(org);
        }

        org.setName(newName);
        org.setUpdatedOn(System.currentTimeMillis());
        organizationRepository.save(org);

        auditService.log(org.getId(), employee.getId(), "ORG_RENAMED",
                "Company renamed: " + oldName + " -> " + newName);

        return toMeResponse(org);
    }

    /** Dashboard cards. */
    @Transactional(readOnly = true)
    public OrganizationStatsResponse getStats() {
        return new OrganizationStatsResponse(
                organizationRepository.count(),
                organizationRepository.countByStatus(OrganizationStatus.ACTIVE.name()),
                organizationRepository.countByStatus(OrganizationStatus.PENDING_APPROVAL.name()),
                organizationRepository.countByStatus(OrganizationStatus.SUSPENDED.name()),
                documentRepository.countByStatus("PENDING"));
    }

    /** Companies table: search by name or code, filter by status, newest first. */
    @Transactional(readOnly = true)
    public PageResponse<OrganizationListItem> listOrganizations(
            String search, String status, int page, int size) {

        String statusFilter = normalizeStatus(status);
        String pattern = (search == null || search.isBlank())
                ? "%"
                : SearchUtils.toLikePattern(search.trim());

        PageRequest pageRequest = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdOn"));

        Page<Organization> result =
                organizationRepository.search(statusFilter, pattern, pageRequest);

        List<UUID> ids = result.getContent().stream().map(Organization::getId).toList();
        Map<UUID, Long> adminCounts = loadAdminCounts(ids);
        Map<UUID, Map<String, Long>> docCounts = loadDocumentCounts(ids);

        return PageResponse.from(result.map(org -> toListItem(
                org,
                adminCounts.getOrDefault(org.getId(), 0L),
                summarizeDocuments(docCounts.get(org.getId())))));
    }

    /**
     * System admin adds a company: company is ACTIVE right away and the owner
     * gets an email link to set a password. The email is sent after commit.
     */
    @Transactional
    public OrganizationListItem createOrganization(
            CreateOrganizationRequest request, String actorEmail) {

        Employee actor = employeeRepository.findByEmail(actorEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String email = request.ownerEmail().trim().toLowerCase();
        long now = System.currentTimeMillis();

        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("A user with this email already exists.");
        }
        if (invitationRepository.existsLiveByEmail(email, now)) {
            throw new BadRequestException("This email already has a pending invitation.");
        }

        Organization organization = new Organization();
        organization.setName(request.name().trim());
        organization.setOrgCode(generateUniqueOrgCode());
        organization.setStatus(OrganizationStatus.ACTIVE.name());
        organization.setSource("SYSTEM_ADMIN_CREATED");
        organization.setCreatedBy(actor.getId());
        organization.setCreatedOn(now);
        organization.setUpdatedOn(now);
        organizationRepository.save(organization);

        invitationService.createAdminInvitation(
                organization,
                request.ownerFirstName().trim(),
                request.ownerLastName().trim(),
                email,
                actor.getId());

        auditService.log(organization.getId(), actor.getId(),
                "ORG_CREATED", "Created by system admin");

        return toListItem(organization, 0, "NONE");
    }

    // =========================================================
    // TASK 095 — Branding

    /** Admin: presigned upload URL for a logo. */
    @Transactional(readOnly = true)
    public String logoUploadUrl(String email, String fileName, String contentType) {
        Employee actor = requireCompanyAdmin(email);

        if (fileName == null || fileName.isBlank()) {
            throw new BadRequestException("fileName is required");
        }
        if (contentType == null
                || !(contentType.equalsIgnoreCase("image/png")
                || contentType.equalsIgnoreCase("image/jpeg"))) {
            throw new BadRequestException("Logo must be PNG or JPG");
        }

        String ext = contentType.equalsIgnoreCase("image/png") ? ".png" : ".jpg";
        String key = "branding/" + actor.getOrganizationId() + "/logo" + ext;

        return minioStorageService.getPresignedUploadUrl(permanentBucket, key);
    }

    /** Admin: save branding (logo is picked up if it exists in S3 + primary colour). */
    @Transactional
    public OrganizationMeResponse saveBranding(String email, String primaryColor) {
        Employee actor = requireCompanyAdmin(email);

        if (primaryColor == null || !primaryColor.matches("^#[0-9A-Fa-f]{6}$")) {
            throw new BadRequestException("primaryColor must be a hex value like #2563EB");
        }

        Organization org = organizationRepository.findById(actor.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        // If the admin just uploaded a logo, detect its key and store it
        String pngKey = "branding/" + org.getId() + "/logo.png";
        String jpgKey = "branding/" + org.getId() + "/logo.jpg";

        if (minioStorageService.exists(permanentBucket, pngKey)) {
            org.setLogoObjectKey(pngKey);
        } else if (minioStorageService.exists(permanentBucket, jpgKey)) {
            org.setLogoObjectKey(jpgKey);
        }

        org.setPrimaryColor(primaryColor.toUpperCase());
        org.setUpdatedOn(System.currentTimeMillis());
        organizationRepository.save(org);

        auditService.log(org.getId(), actor.getId(), "BRANDING_UPDATED",
                "Primary colour set to " + primaryColor);

        return toMeResponse(org);
    }

    /** Admin: remove the logo. */
    @Transactional
    public OrganizationMeResponse removeLogo(String email) {
        Employee actor = requireCompanyAdmin(email);

        Organization org = organizationRepository.findById(actor.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        if (org.getLogoObjectKey() != null) {
            try {
                minioStorageService.delete(permanentBucket, org.getLogoObjectKey());
            } catch (Exception ignored) { }
            org.setLogoObjectKey(null);
        }

        org.setUpdatedOn(System.currentTimeMillis());
        organizationRepository.save(org);

        auditService.log(org.getId(), actor.getId(),
                "BRANDING_LOGO_REMOVED", "Logo removed");

        return toMeResponse(org);
    }

    private Employee requireCompanyAdmin(String email) {
        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!Roles.ADMIN.equalsIgnoreCase(employee.getRole())) {
            throw new AccessDeniedException("Only a company admin can manage branding.");
        }
        if (employee.getOrganizationId() == null) {
            throw new BadRequestException("No organization linked to this account");
        }
        return employee;
    }

    private OrganizationMeResponse toMeResponse(Organization org) {
        String logoUrl = null;
        if (org.getLogoObjectKey() != null && !org.getLogoObjectKey().isBlank()) {
            logoUrl = minioStorageService.getSignedUrl(permanentBucket, org.getLogoObjectKey());
        }
        return new OrganizationMeResponse(
                org.getId(),
                org.getName(),
                org.getOrgCode(),
                org.getStatus(),
                org.getRejectionReason(),
                org.getSuspendReason(),
                logoUrl,
                org.getPrimaryColor());
    }

    // ---------------------------------------------------------------

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "";
        }
        try {
            return OrganizationStatus.valueOf(status.trim().toUpperCase()).name();
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid status filter.");
        }
    }

    private String generateUniqueOrgCode() {
        for (int attempt = 0; attempt < CODE_MAX_ATTEMPTS; attempt++) {
            StringBuilder code = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
            }
            if (!organizationRepository.existsByOrgCode(code.toString())
                    && !employeeRepository.existsByEmpIdStartingWith(code + "_")) {
                return code.toString();
            }
        }
        throw new IllegalStateException("Could not generate a unique company code");
    }

    // One query for the whole page (no N+1)
    private Map<UUID, Long> loadAdminCounts(Collection<UUID> ids) {
        Map<UUID, Long> counts = new HashMap<>();
        if (ids.isEmpty()) {
            return counts;
        }
        for (Object[] row : employeeRepository.countAdminsByOrganizationIds(ids)) {
            counts.put((UUID) row[0], (Long) row[1]);
        }
        return counts;
    }

    // One query for the whole page (no N+1)
    private Map<UUID, Map<String, Long>> loadDocumentCounts(Collection<UUID> ids) {
        Map<UUID, Map<String, Long>> counts = new HashMap<>();
        if (ids.isEmpty()) {
            return counts;
        }
        for (Object[] row : documentRepository.countByOrganizationIdsGroupedByStatus(ids)) {
            counts.computeIfAbsent((UUID) row[0], k -> new HashMap<>())
                    .put((String) row[1], (Long) row[2]);
        }
        return counts;
    }

    /** NONE, INCOMPLETE, PENDING, REJECTED or VERIFIED (see OrganizationListItem). */
    static String summarizeDocuments(Map<String, Long> byStatus) {

        if (byStatus == null || byStatus.isEmpty()) {
            return "NONE";
        }
        if (byStatus.getOrDefault("REJECTED", 0L) > 0) {
            return "REJECTED";
        }
        if (byStatus.getOrDefault("PENDING", 0L) > 0) {
            return "PENDING";
        }
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return total < REQUIRED_DOCUMENTS ? "INCOMPLETE" : "VERIFIED";
    }

    private OrganizationListItem toListItem(
            Organization org, long adminCount, String docsStatus) {
        return new OrganizationListItem(
                org.getId(),
                org.getName(),
                org.getOrgCode(),
                org.getStatus(),
                docsStatus,
                adminCount,
                org.getCreatedOn());
    }
}
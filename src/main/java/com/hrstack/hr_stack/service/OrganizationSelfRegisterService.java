package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.RegisterOrganizationRequest;
import com.hrstack.hr_stack.dto.RegisterOrganizationResponse;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.enums.OrganizationStatus;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.RegistrationRateLimiter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.UUID;

/** Public: a company registers itself and waits for the System Admin to approve. */
@Service
public class OrganizationSelfRegisterService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int    CODE_LENGTH   = 6;
    private static final int    CODE_MAX_TRIES = 10;
    private static final SecureRandom RANDOM  = new SecureRandom();

    private final OrganizationRepository organizationRepository;
    private final EmployeeRepository employeeRepository;
    private final OrganizationDocumentService documentService;
    private final OrganizationAuditService auditService;
    private final EmailVerificationService emailVerificationService;
    private final RegistrationRateLimiter rateLimiter;

    public OrganizationSelfRegisterService(OrganizationRepository organizationRepository,
                                           EmployeeRepository employeeRepository,
                                           OrganizationDocumentService documentService,
                                           OrganizationAuditService auditService,
                                           EmailVerificationService emailVerificationService,
                                           RegistrationRateLimiter rateLimiter) {
        this.organizationRepository = organizationRepository;
        this.employeeRepository = employeeRepository;
        this.documentService = documentService;
        this.auditService = auditService;
        this.emailVerificationService = emailVerificationService;
        this.rateLimiter = rateLimiter;
    }

    @Transactional
    public RegisterOrganizationResponse register(RegisterOrganizationRequest request, String clientIp) {

        rateLimiter.checkAllowed(clientIp);

        String email = request.getOwnerEmail().trim().toLowerCase(Locale.ROOT);
        String orgName = request.getOrgName().trim();

        // 1. Email must have passed OTP in this session
        emailVerificationService.assertVerified(email);

        // 2. Duplicate checks
        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("A user with this email already exists.");
        }
        if (organizationRepository.existsByOwnerEmailIgnoreCase(email)) {
            throw new BadRequestException("A company is already registered with this email.");
        }

        // 3. Create organization (PENDING_APPROVAL, SELF_REGISTERED)
        long now = System.currentTimeMillis();
        Organization org = new Organization();
        org.setName(orgName);
        org.setOrgCode(generateUniqueCode());
        org.setStatus(OrganizationStatus.PENDING_APPROVAL.name());
        org.setSource("SELF_REGISTERED");
        org.setOwnerFirstName(request.getOwnerFirstName().trim());
        org.setOwnerLastName(request.getOwnerLastName().trim());
        org.setOwnerEmail(email);
        org.setCreatedOn(now);
        org.setUpdatedOn(now);
        org = organizationRepository.save(org);

        // 4. Upload both documents (reuses existing document service — validates type/size)
        UUID orgId = org.getId();
        documentService.upload(orgId, "UDYAM",    request.getUdyamNumber(),   request.getUdyamFile(),   null);
        documentService.upload(orgId, "SHOP_ACT", request.getShopActNumber(), request.getShopActFile(), null);

        // 5. Audit
        auditService.log(orgId, null, "SELF_REGISTERED", "Company self-registered; awaiting approval");

        // 6. Consume the email OTP so it cannot be reused
        emailVerificationService.consume(email);

        // 7. Count the attempt for the rate limiter
        rateLimiter.recordAttempt(clientIp);

        return new RegisterOrganizationResponse(
                orgId,
                org.getName(),
                org.getStatus(),
                "Your company has been submitted. We will review it shortly.");
    }

    private String generateUniqueCode() {
        for (int i = 0; i < CODE_MAX_TRIES; i++) {
            String code = randomCode();
            if (!organizationRepository.existsByOrgCode(code)
                    && !employeeRepository.existsByEmpIdStartingWith(code + "_")) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique company code");
    }

    private String randomCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }
}
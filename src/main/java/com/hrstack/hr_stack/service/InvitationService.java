package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.AcceptInvitationRequest;
import com.hrstack.hr_stack.dto.InvitationValidateResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Invitation;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.enums.EmployeeStatus;
import com.hrstack.hr_stack.enums.OrganizationStatus;
import com.hrstack.hr_stack.event.InvitationCreatedEvent;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.InvitationRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.Roles;
import com.hrstack.hr_stack.util.TokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Creates, checks and accepts invitation links.
 * TASK 076 handles company owner (ADMIN) invites. Employee invites come in TASK 078.
 */
@Service
public class InvitationService {

    static final String MSG_INVALID = "This link is invalid.";
    static final String MSG_USED = "This link has already been used.";
    static final String MSG_EXPIRED = "This link has expired. Ask for a new one.";
    static final String MSG_ORG_UNAVAILABLE = "This company is not available.";

    private static final long HOUR_MS = 60L * 60 * 1000;

    private final InvitationRepository invitationRepository;
    private final OrganizationRepository organizationRepository;
    private final EmployeeRepository employeeRepository;
    private final EmpIdGenerator empIdGenerator;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.invitation.ttl-hours:168}")
    private long ttlHours;

    public InvitationService(InvitationRepository invitationRepository,
                             OrganizationRepository organizationRepository,
                             EmployeeRepository employeeRepository,
                             EmpIdGenerator empIdGenerator,
                             PasswordEncoder passwordEncoder,
                             ApplicationEventPublisher eventPublisher) {
        this.invitationRepository = invitationRepository;
        this.organizationRepository = organizationRepository;
        this.employeeRepository = employeeRepository;
        this.empIdGenerator = empIdGenerator;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
    }

    /** Saves an ADMIN invitation and queues the email (sent after the transaction commits). */
    @Transactional
    public void createAdminInvitation(Organization organization,
                                      String firstName,
                                      String lastName,
                                      String email,
                                      UUID invitedBy) {

        long now = System.currentTimeMillis();
        String rawToken = TokenUtil.generateToken();

        Invitation invitation = new Invitation();
        invitation.setOrganizationId(organization.getId());
        invitation.setEmail(email);
        invitation.setRole(Roles.ADMIN);
        invitation.setTokenHash(TokenUtil.sha256Hex(rawToken));
        invitation.setInvitedBy(invitedBy);
        invitation.setFirstName(firstName);
        invitation.setLastName(lastName);
        invitation.setCreatedOn(now);
        invitation.setExpiresOn(now + ttlHours * HOUR_MS);
        invitationRepository.save(invitation);

        eventPublisher.publishEvent(new InvitationCreatedEvent(
                organization.getId(),
                organization.getName(),
                email,
                firstName,
                rawToken,
                invitation.getExpiresOn()));
    }

    /** Public: used by the Set Password page to show company and email, or the reason it cannot be used. */
    @Transactional(readOnly = true)
    public InvitationValidateResponse validate(String token) {

        Invitation invitation = loadUsableInvitation(token, false);
        Organization organization = loadAvailableOrganization(invitation);

        return new InvitationValidateResponse(
                organization.getName(),
                invitation.getEmail(),
                invitation.getRole(),
                invitation.getFirstName(),
                invitation.getLastName());
    }

    /** Public: creates the company owner's account and marks the link as used. */
    @Transactional
    public void accept(AcceptInvitationRequest request) {

        // Row lock: a second click at the same moment waits, then sees "already used"
        Invitation invitation = loadUsableInvitation(request.token(), true);

        if (!Roles.ADMIN.equals(invitation.getRole())) {
            throw new BadRequestException("Please use the registration page for this invitation.");
        }

        Organization organization = loadAvailableOrganization(invitation);

        if (employeeRepository.existsByEmailIgnoreCase(invitation.getEmail())) {
            throw new BadRequestException("An account with this email already exists.");
        }

        String mobile = request.mobile().trim();
        if (employeeRepository.existsByMobile(mobile)) {
            throw new BadRequestException("This mobile number is already used.");
        }

        long now = System.currentTimeMillis();

        Employee owner = new Employee();
        owner.setEmpId(empIdGenerator.next(organization.getId()));
        owner.setFirstName(invitation.getFirstName());
        owner.setLastName(invitation.getLastName());
        owner.setEmail(invitation.getEmail());   // email is proven by the link, no OTP needed
        owner.setMobile(mobile);
        owner.setPassword(passwordEncoder.encode(request.password()));
        owner.setRole(Roles.ADMIN);
        owner.setStatus(EmployeeStatus.ACTIVE.name());
        owner.setTwoFactorEnabled(true);
        owner.setOrganizationId(organization.getId());
        owner.setCreatedOn(now);
        owner.setUpdatedOn(now);

        Employee saved = employeeRepository.save(owner);

        invitation.setUsedOn(now);
        invitation.setAcceptedUserId(saved.getId());
    }

    // ---------------------------------------------------------------

    private Invitation loadUsableInvitation(String token, boolean lock) {

        if (token == null || token.isBlank() || token.length() > 100) {
            throw new BadRequestException(MSG_INVALID);
        }

        String hash = TokenUtil.sha256Hex(token.trim());

        Invitation invitation = (lock
                ? invitationRepository.findByTokenHashForUpdate(hash)
                : invitationRepository.findByTokenHash(hash))
                .orElseThrow(() -> new BadRequestException(MSG_INVALID));

        if (invitation.getUsedOn() != null) {
            throw new BadRequestException(MSG_USED);
        }
        if (invitation.getRevokedOn() != null) {
            throw new BadRequestException(MSG_INVALID);
        }
        if (invitation.getExpiresOn() < System.currentTimeMillis()) {
            throw new BadRequestException(MSG_EXPIRED);
        }
        return invitation;
    }

    private Organization loadAvailableOrganization(Invitation invitation) {

        Organization organization = organizationRepository
                .findById(invitation.getOrganizationId())
                .orElseThrow(() -> new BadRequestException(MSG_INVALID));

        String status = organization.getStatus();
        boolean available = OrganizationStatus.ACTIVE.name().equals(status)
                || OrganizationStatus.PENDING_APPROVAL.name().equals(status);

        if (!available) {
            throw new BadRequestException(MSG_ORG_UNAVAILABLE);
        }
        return organization;
    }
}
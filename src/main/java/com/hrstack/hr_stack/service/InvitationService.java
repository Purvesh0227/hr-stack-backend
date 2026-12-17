package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.AcceptInvitationRequest;
import com.hrstack.hr_stack.dto.InvitationValidateResponse;
import com.hrstack.hr_stack.dto.InviteAdminRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Invitation;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.enums.EmployeeStatus;
import com.hrstack.hr_stack.enums.OrganizationStatus;
import com.hrstack.hr_stack.event.InvitationCreatedEvent;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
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

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class InvitationService {

    static final String MSG_INVALID = "This link is invalid.";
    static final String MSG_USED = "This link has already been used.";
    static final String MSG_EXPIRED = "This link has expired. Ask for a new one.";
    static final String MSG_ORG_UNAVAILABLE = "This company is not available.";

    static final String ROLE_EMPLOYEE = "EMPLOYEE";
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

    // ---------------- ADMIN invite (TASK 076, used by System Admin) ----------------

    @Transactional
    public void createAdminInvitation(Organization organization,
                                      String firstName,
                                      String lastName,
                                      String email,
                                      UUID invitedBy) {
        issue(organization, firstName, lastName, email, Roles.ADMIN, invitedBy);
    }

    // ---------------- EMPLOYEE invites----------------

    @Transactional
    public Invitation inviteEmployee(UUID orgId, InviteAdminRequest request, UUID actorId) {

        Organization org = loadActiveOrgForEmployees(orgId);

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();

        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("A user with this email already exists.");
        }
        if (invitationRepository.existsLiveByEmail(email, now)) {
            throw new BadRequestException("This email already has a pending invitation.");
        }

        return issue(org, request.firstName().trim(), request.lastName().trim(),
                email, ROLE_EMPLOYEE, actorId);
    }

    @Transactional(readOnly = true)
    public List<Invitation> listPendingEmployees(UUID orgId) {
        return invitationRepository.findLiveEmployeeInvites(orgId, System.currentTimeMillis());
    }

    /** Old link dies (revoked), new link is created with a new token. */
    @Transactional
    public Invitation resendEmployee(UUID orgId, UUID inviteId, UUID actorId) {

        Invitation old = loadOwnedPendingEmployeeInvite(orgId, inviteId);
        Organization org = loadActiveOrgForEmployees(orgId);

        old.setRevokedOn(System.currentTimeMillis());
        // Flush first: the partial unique index allows only one live invite per email.
        invitationRepository.saveAndFlush(old);

        return issue(org, old.getFirstName(), old.getLastName(),
                old.getEmail(), ROLE_EMPLOYEE, actorId);
    }

    @Transactional
    public void cancelEmployee(UUID orgId, UUID inviteId) {
        Invitation invite = loadOwnedPendingEmployeeInvite(orgId, inviteId);
        invite.setRevokedOn(System.currentTimeMillis());
        invitationRepository.save(invite);
    }


    // ---------------- ADMIN invites by org admin (TASK 078) ----------------

    @Transactional
    public Invitation inviteAdminByOrgAdmin(UUID orgId, InviteAdminRequest request, UUID actorId) {

        Organization org = loadActiveOrgForEmployees(orgId);

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();

        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("A user with this email already exists.");
        }
        if (invitationRepository.existsLiveByEmail(email, now)) {
            throw new BadRequestException("This email already has a pending invitation.");
        }

        return issue(org, request.firstName().trim(), request.lastName().trim(),
                email, Roles.ADMIN, actorId);
    }

    @Transactional(readOnly = true)
    public List<Invitation> listPendingAdmins(UUID orgId) {
        return invitationRepository.findLiveAdminInvites(orgId, System.currentTimeMillis());
    }

    @Transactional
    public Invitation resendAdmin(UUID orgId, UUID inviteId, UUID actorId) {

        Invitation old = loadOwnedPendingAdminInvite(orgId, inviteId);
        Organization org = loadActiveOrgForEmployees(orgId);

        old.setRevokedOn(System.currentTimeMillis());
        invitationRepository.saveAndFlush(old);

        return issue(org, old.getFirstName(), old.getLastName(),
                old.getEmail(), Roles.ADMIN, actorId);
    }

    @Transactional
    public void cancelAdmin(UUID orgId, UUID inviteId) {
        Invitation invite = loadOwnedPendingAdminInvite(orgId, inviteId);
        invite.setRevokedOn(System.currentTimeMillis());
        invitationRepository.save(invite);
    }

    private Invitation loadOwnedPendingAdminInvite(UUID orgId, UUID inviteId) {
        Invitation invite = invitationRepository.findByIdAndOrganizationId(inviteId, orgId)
                .filter(i -> Roles.ADMIN.equals(i.getRole()))
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
        if (invite.getUsedOn() != null || invite.getRevokedOn() != null) {
            throw new BadRequestException("This invitation is no longer pending.");
        }
        return invite;
    }

    // ---------------- PUBLIC: Set Password / Register page ----------------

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

    /**
     * Public: ADMIN invite -> owner account (TASK 076).
     * EMPLOYEE invite -> employee account, org must be ACTIVE, no OTP (TASK 078).
     */
    @Transactional
    public void accept(AcceptInvitationRequest request) {

        Invitation invitation = loadUsableInvitation(request.token(), true);
        Organization organization = loadAvailableOrganization(invitation);

        boolean isAdmin = Roles.ADMIN.equals(invitation.getRole());

        if (!isAdmin && !OrganizationStatus.ACTIVE.name().equals(organization.getStatus())) {
            throw new BadRequestException(MSG_ORG_UNAVAILABLE);
        }

        if (employeeRepository.existsByEmailIgnoreCase(invitation.getEmail())) {
            throw new BadRequestException("An account with this email already exists.");
        }

        String mobile = request.mobile().trim();
        if (employeeRepository.existsByMobile(mobile)) {
            throw new BadRequestException("This mobile number is already used.");
        }

        long now = System.currentTimeMillis();

        Employee user = new Employee();
        user.setEmpId(empIdGenerator.next(organization.getId()));
        user.setFirstName(invitation.getFirstName());
        user.setLastName(invitation.getLastName());
        user.setEmail(invitation.getEmail());   // email proven by link, no OTP
        user.setMobile(mobile);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(invitation.getRole());
        user.setStatus(isAdmin
                ? EmployeeStatus.ACTIVE.name()
                : EmployeeStatus.PENDING.name());
        user.setTwoFactorEnabled(isAdmin);
        user.setOrganizationId(organization.getId());
        user.setCreatedOn(now);
        user.setUpdatedOn(now);

        Employee saved = employeeRepository.save(user);

        invitation.setUsedOn(now);
        invitation.setAcceptedUserId(saved.getId());
    }

    // ---------------- HELPERS ----------------

    private Invitation issue(Organization org, String firstName, String lastName,
                             String email, String role, UUID invitedBy) {

        long now = System.currentTimeMillis();
        String rawToken = TokenUtil.generateToken();

        Invitation invitation = new Invitation();
        invitation.setOrganizationId(org.getId());
        invitation.setEmail(email);
        invitation.setRole(role);
        invitation.setTokenHash(TokenUtil.sha256Hex(rawToken));
        invitation.setInvitedBy(invitedBy);
        invitation.setFirstName(firstName);
        invitation.setLastName(lastName);
        invitation.setCreatedOn(now);
        invitation.setExpiresOn(now + ttlHours * HOUR_MS);
        invitationRepository.saveAndFlush(invitation);

        // Email is sent only after commit
        eventPublisher.publishEvent(new InvitationCreatedEvent(
                org.getId(),
                org.getName(),
                email,
                firstName,
                role,
                rawToken,
                invitation.getExpiresOn()));

        return invitation;
    }

    private Organization loadActiveOrgForEmployees(UUID orgId) {
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
        if (!OrganizationStatus.ACTIVE.name().equals(org.getStatus())) {
            throw new BadRequestException("Employees can only be invited to an active company.");
        }
        return org;
    }

    private Invitation loadOwnedPendingEmployeeInvite(UUID orgId, UUID inviteId) {
        Invitation invite = invitationRepository.findByIdAndOrganizationId(inviteId, orgId)
                .filter(i -> ROLE_EMPLOYEE.equals(i.getRole()))
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
        if (invite.getUsedOn() != null || invite.getRevokedOn() != null) {
            throw new BadRequestException("This invitation is no longer pending.");
        }
        return invite;
    }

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
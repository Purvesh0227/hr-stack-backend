package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.InvitationValidateResponse;
import com.hrstack.hr_stack.entity.Invitation;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.InvitationRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.util.TokenUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class InvitationServiceTest {

    private static final String TOKEN = "test-token-123";

    @Mock InvitationRepository invitationRepository;
    @Mock OrganizationRepository organizationRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock EmpIdGenerator empIdGenerator;
    @Mock PasswordEncoder passwordEncoder;
    @Mock ApplicationEventPublisher eventPublisher;

    InvitationService service;
    UUID orgId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new InvitationService(invitationRepository, organizationRepository,
                employeeRepository, empIdGenerator, passwordEncoder, eventPublisher);
    }

    private Invitation invitation(Long usedOn, Long revokedOn, long expiresOn) {
        Invitation i = new Invitation();
        i.setOrganizationId(orgId);
        i.setEmail("owner@example.com");
        i.setRole("ADMIN");
        i.setFirstName("Asha");
        i.setLastName("Rao");
        i.setUsedOn(usedOn);
        i.setRevokedOn(revokedOn);
        i.setExpiresOn(expiresOn);
        lenient().when(invitationRepository.findByTokenHash(TokenUtil.sha256Hex(TOKEN)))
                .thenReturn(Optional.of(i));
        return i;
    }

    private void organization(String status) {
        Organization o = new Organization();
        o.setName("Acme");
        o.setStatus(status);
        lenient().when(organizationRepository.findById(orgId)).thenReturn(Optional.of(o));
    }

    private long future() { return System.currentTimeMillis() + 60_000; }

    @Test
    void validate_validLink_returnsCompanyAndEmail() {
        invitation(null, null, future());
        organization("ACTIVE");

        InvitationValidateResponse response = service.validate(TOKEN);

        assertEquals("Acme", response.organizationName());
        assertEquals("owner@example.com", response.email());
    }

    @Test
    void validate_unknownToken_isInvalid() {
        lenient().when(invitationRepository.findByTokenHash(TokenUtil.sha256Hex("nope")))
                .thenReturn(Optional.empty());

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.validate("nope"));
        assertEquals(InvitationService.MSG_INVALID, ex.getMessage());
    }

    @Test
    void validate_blankToken_isInvalid() {
        assertThrows(BadRequestException.class, () -> service.validate("  "));
    }

    @Test
    void validate_usedLink_saysAlreadyUsed() {
        invitation(System.currentTimeMillis(), null, future());

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.validate(TOKEN));
        assertEquals(InvitationService.MSG_USED, ex.getMessage());
    }

    @Test
    void validate_expiredLink_saysExpired() {
        invitation(null, null, System.currentTimeMillis() - 1_000);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.validate(TOKEN));
        assertEquals(InvitationService.MSG_EXPIRED, ex.getMessage());
    }

    @Test
    void validate_suspendedCompany_isUnavailable() {
        invitation(null, null, future());
        organization("SUSPENDED");

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.validate(TOKEN));
        assertEquals(InvitationService.MSG_ORG_UNAVAILABLE, ex.getMessage());
    }
}
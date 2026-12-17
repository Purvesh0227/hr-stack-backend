package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.RegisterOrganizationRequest;
import com.hrstack.hr_stack.dto.RegisterOrganizationResponse;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.RegistrationRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrganizationSelfRegisterService")
class OrganizationSelfRegisterServiceTest {

    @Mock private OrganizationRepository organizationRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private OrganizationDocumentService documentService;
    @Mock private OrganizationAuditService auditService;
    @Mock private EmailVerificationService emailVerificationService;
    @Mock private RegistrationRateLimiter rateLimiter;

    @InjectMocks
    private OrganizationSelfRegisterService service;

    private RegisterOrganizationRequest request;

    @BeforeEach
    void setUp() {
        request = new RegisterOrganizationRequest();
        request.setOrgName("Demo Self Co");
        request.setOwnerFirstName("Owner");
        request.setOwnerLastName("One");
        request.setOwnerEmail("owner@demo-self.test");
        request.setUdyamNumber("UDYAM-XYZ");
        request.setShopActNumber("SHOP-XYZ");
        request.setUdyamFile(pdf("udyam.pdf"));
        request.setShopActFile(pdf("shop-act.pdf"));
    }

    private MockMultipartFile pdf(String name) {
        return new MockMultipartFile("file", name, "application/pdf",
                new byte[]{0x25, 0x50, 0x44, 0x46, 0x0A});
    }

    private Organization savedOrg() {
        Organization o = new Organization();
        o.setId(UUID.randomUUID());
        o.setName("Demo Self Co");
        o.setOrgCode("ABCD12");
        o.setStatus("PENDING_APPROVAL");
        o.setSource("SELF_REGISTERED");
        return o;
    }

    @Test
    @DisplayName("happy path: creates org, uploads both docs, audits, consumes OTP")
    void happy() {
        Organization saved = savedOrg();
        when(organizationRepository.existsByOwnerEmailIgnoreCase(anyString())).thenReturn(false);
        when(employeeRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(organizationRepository.existsByOrgCode(anyString())).thenReturn(false);
        when(employeeRepository.existsByEmpIdStartingWith(anyString())).thenReturn(false);
        when(organizationRepository.save(any(Organization.class))).thenReturn(saved);

        RegisterOrganizationResponse resp = service.register(request, "10.0.0.1");

        assertEquals(saved.getId(), resp.organizationId());
        assertEquals("PENDING_APPROVAL", resp.status());

        verify(emailVerificationService).assertVerified("owner@demo-self.test");
        verify(emailVerificationService).consume("owner@demo-self.test");
        verify(documentService).upload(eq(saved.getId()), eq("UDYAM"), eq("UDYAM-XYZ"), any(), isNull());
        verify(documentService).upload(eq(saved.getId()), eq("SHOP_ACT"), eq("SHOP-XYZ"), any(), isNull());
        verify(auditService).log(eq(saved.getId()), isNull(), eq("SELF_REGISTERED"), anyString());
        verify(rateLimiter).checkAllowed("10.0.0.1");
        verify(rateLimiter).recordAttempt("10.0.0.1");
    }

    @Test
    @DisplayName("duplicate email (existing user) -> BadRequest, no org created")
    void duplicateUserEmail() {
        when(employeeRepository.existsByEmailIgnoreCase("owner@demo-self.test")).thenReturn(true);

        assertThrows(BadRequestException.class, () -> service.register(request, "10.0.0.1"));
        verify(organizationRepository, never()).save(any());
    }

    @Test
    @DisplayName("duplicate email (existing org owner) -> BadRequest, no org created")
    void duplicateOrgOwnerEmail() {
        when(employeeRepository.existsByEmailIgnoreCase("owner@demo-self.test")).thenReturn(false);
        when(organizationRepository.existsByOwnerEmailIgnoreCase("owner@demo-self.test")).thenReturn(true);

        assertThrows(BadRequestException.class, () -> service.register(request, "10.0.0.1"));
        verify(organizationRepository, never()).save(any());
    }

    @Test
    @DisplayName("email OTP not verified -> BadRequest, no org created")
    void unverifiedEmail() {
        doThrow(new BadRequestException("Email not verified"))
                .when(emailVerificationService).assertVerified("owner@demo-self.test");

        assertThrows(BadRequestException.class, () -> service.register(request, "10.0.0.1"));
        verify(organizationRepository, never()).save(any());
    }

    @Test
    @DisplayName("rate limit exceeded -> BadRequest, no org created")
    void rateLimited() {
        doThrow(new BadRequestException("Too many registration attempts"))
                .when(rateLimiter).checkAllowed("10.0.0.1");

        assertThrows(BadRequestException.class, () -> service.register(request, "10.0.0.1"));
        verify(organizationRepository, never()).save(any());
    }

    @Test
    @DisplayName("wrong file type propagates the document service error")
    void wrongFileTypePropagates() {
        Organization saved = savedOrg();
        when(organizationRepository.existsByOwnerEmailIgnoreCase(anyString())).thenReturn(false);
        when(employeeRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(organizationRepository.existsByOrgCode(anyString())).thenReturn(false);
        when(employeeRepository.existsByEmpIdStartingWith(anyString())).thenReturn(false);
        when(organizationRepository.save(any(Organization.class))).thenReturn(saved);

        doThrow(new BadRequestException("Only PDF, JPG or PNG files are allowed."))
                .when(documentService).upload(eq(saved.getId()), anyString(), anyString(), any(), isNull());

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.register(request, "10.0.0.1"));
        org.junit.jupiter.api.Assertions.assertTrue(
                ex.getMessage().contains("PDF") || ex.getMessage().contains("allowed"));
    }
}
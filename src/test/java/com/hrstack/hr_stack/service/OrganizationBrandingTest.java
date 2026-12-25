package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.OrganizationMeResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.InvitationRepository;
import com.hrstack.hr_stack.repository.OrganizationDocumentRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrganizationBrandingTest {

    @Mock private EmployeeRepository employeeRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private OrganizationDocumentRepository documentRepository;
    @Mock private InvitationRepository invitationRepository;
    @Mock private InvitationService invitationService;
    @Mock private OrganizationAuditService auditService;
    @Mock private MinioStorageService minioStorageService;

    @InjectMocks private OrganizationService service;

    private final UUID ORG = UUID.randomUUID();
    private Employee admin;
    private Employee employee;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "permanentBucket", "test-bucket");

        admin = new Employee();
        admin.setId(UUID.randomUUID());
        admin.setEmail("admin@test.local");
        admin.setRole("ADMIN");
        admin.setOrganizationId(ORG);

        employee = new Employee();
        employee.setId(UUID.randomUUID());
        employee.setEmail("emp@test.local");
        employee.setRole("EMPLOYEE");
        employee.setOrganizationId(ORG);
    }

    @Test
    void saveBranding_rejectsInvalidColor() {
        when(employeeRepository.findByEmail("admin@test.local"))
                .thenReturn(Optional.of(admin));

        assertThrows(BadRequestException.class,
                () -> service.saveBranding("admin@test.local", "blue"));
    }

    @Test
    void saveBranding_employeeIsForbidden() {
        when(employeeRepository.findByEmail("emp@test.local"))
                .thenReturn(Optional.of(employee));

        assertThrows(AccessDeniedException.class,
                () -> service.saveBranding("emp@test.local", "#2563EB"));
    }

    @Test
    void saveBranding_savesColor() {
        Organization org = new Organization();
        org.setId(ORG);
        org.setName("Acme");
        org.setPrimaryColor(null);

        when(employeeRepository.findByEmail("admin@test.local"))
                .thenReturn(Optional.of(admin));
        when(organizationRepository.findById(ORG)).thenReturn(Optional.of(org));
        when(organizationRepository.save(any(Organization.class)))
                .thenAnswer(i -> i.getArgument(0));
        when(minioStorageService.exists(anyString(), anyString())).thenReturn(false);

        OrganizationMeResponse res = service.saveBranding("admin@test.local", "#e11d48");

        assertEquals("#E11D48", res.primaryColor());
        verify(auditService).log(eq(ORG), eq(admin.getId()),
                eq("BRANDING_UPDATED"), anyString());
    }

    @Test
    void uploadUrl_requiresPngOrJpg() {
        when(employeeRepository.findByEmail("admin@test.local"))
                .thenReturn(Optional.of(admin));

        assertThrows(BadRequestException.class,
                () -> service.logoUploadUrl("admin@test.local", "logo.svg", "image/svg+xml"));
    }
}
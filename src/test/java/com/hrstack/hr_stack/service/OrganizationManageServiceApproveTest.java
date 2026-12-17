package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.entity.OrganizationDocument;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.InvitationRepository;
import com.hrstack.hr_stack.repository.OrganizationAuditLogRepository;
import com.hrstack.hr_stack.repository.OrganizationDocumentRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.hibernate.query.restriction.Restriction.any;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrganizationManageService.approve — owner auto-invite (TASK 079)")
class OrganizationManageServiceApproveTest {

    @Mock private OrganizationRepository organizationRepository;
    @Mock private OrganizationDocumentRepository documentRepository;
    @Mock private OrganizationAuditLogRepository auditLogRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private InvitationRepository invitationRepository;
    @Mock private InvitationService invitationService;
    @Mock private OrganizationAuditService auditService;

    @InjectMocks
    private OrganizationManageService service;

    private static Organization selfRegistered(UUID id) {
        Organization o = new Organization();
        o.setId(id);
        o.setName("Demo Self Co");
        o.setOrgCode("ABCD12");
        o.setStatus("PENDING_APPROVAL");
        o.setSource("SELF_REGISTERED");
        o.setOwnerFirstName("Owner");
        o.setOwnerLastName("One");
        o.setOwnerEmail("owner@demo-self.test");
        return o;
    }

    private static Organization systemAdminCreated(UUID id) {
        Organization o = new Organization();
        o.setId(id);
        o.setName("Admin-created Co");
        o.setOrgCode("WXYZ99");
        o.setStatus("PENDING_APPROVAL");
        o.setSource("SYSTEM_ADMIN_CREATED");
        return o;
    }

    private static OrganizationDocument verifiedDoc(UUID orgId, String type) {
        OrganizationDocument d = new OrganizationDocument();
        d.setOrganizationId(orgId);
        d.setDocType(type);
        d.setStatus("VERIFIED");
        return d;
    }

    @Test
    @DisplayName("self-registered org: approve fires createAdminInvitation + OWNER_INVITED audit")
    void approvesAndInvitesOwner() {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        Organization org = selfRegistered(id);

        when(organizationRepository.findById(id)).thenReturn(Optional.of(org));
        when(organizationRepository.save(any(Organization.class))).thenReturn(org);
        when(documentRepository.findByOrganizationId(id)).thenReturn(List.of(
                verifiedDoc(id, "UDYAM"), verifiedDoc(id, "SHOP_ACT")));
        when(employeeRepository.findByOrganizationIdAndRoleIgnoreCase(eq(id), anyString()))
                .thenReturn(List.of());
        when(employeeRepository.countByOrganizationIdAndRoleIgnoreCase(eq(id), anyString()))
                .thenReturn(0L);

        service.approve(id, actor);

        verify(invitationService).createAdminInvitation(
                eq(org), eq("Owner"), eq("One"), eq("owner@demo-self.test"), eq(actor));
        verify(auditService).log(eq(id), eq(actor), eq("OWNER_INVITED"), anyString());
    }

    @Test
    @DisplayName("system-admin-created org (no owner email): approve does NOT invite anyone")
    void approvesWithoutOwnerInvite() {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        Organization org = systemAdminCreated(id);

        when(organizationRepository.findById(id)).thenReturn(Optional.of(org));
        when(organizationRepository.save(any(Organization.class))).thenReturn(org);
        when(employeeRepository.findByOrganizationIdAndRoleIgnoreCase(eq(id), anyString()))
                .thenReturn(List.of());
        when(employeeRepository.countByOrganizationIdAndRoleIgnoreCase(eq(id), anyString()))
                .thenReturn(0L);

        service.approve(id, actor);

        verify(invitationService, never()).createAdminInvitation(
                any(), anyString(), anyString(), anyString(), any());
    }
}
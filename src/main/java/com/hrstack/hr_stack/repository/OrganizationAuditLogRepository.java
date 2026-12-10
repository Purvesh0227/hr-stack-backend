package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.OrganizationAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrganizationAuditLogRepository
        extends JpaRepository<OrganizationAuditLog, UUID> {
    List<OrganizationAuditLog> findTop50ByOrganizationIdOrderByCreatedOnDesc(UUID organizationId);
}
package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.OrganizationDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationDocumentRepository
        extends JpaRepository<OrganizationDocument, UUID> {

    long countByStatus(String status);

    @Query("""
            select d.organizationId, d.status, count(d)
            from OrganizationDocument d
            where d.organizationId in :orgIds
            group by d.organizationId, d.status
            """)
    List<Object[]> countByOrganizationIdsGroupedByStatus(
            @Param("orgIds") Collection<UUID> orgIds);

    // TASK 077
    List<OrganizationDocument> findByOrganizationId(UUID organizationId);

    Optional<OrganizationDocument> findByOrganizationIdAndDocType(
            UUID organizationId, String docType);
}
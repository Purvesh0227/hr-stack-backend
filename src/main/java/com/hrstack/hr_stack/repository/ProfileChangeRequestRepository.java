package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.ProfileChangeRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

public interface ProfileChangeRequestRepository extends JpaRepository<ProfileChangeRequest, UUID> {

    Optional<ProfileChangeRequest> findByIdAndOrganizationId(UUID id, UUID organizationId);

    long countByOrganizationIdAndStatus(UUID organizationId, String status);

    boolean existsByEmpIdAndFieldNameAndStatus(String empId, String fieldName, String status);

    @Query("""
            SELECT r FROM ProfileChangeRequest r
            WHERE r.organizationId = :orgId
              AND (:status = '' OR r.status = :status)
              AND (LOWER(r.empId) LIKE :pattern ESCAPE '!' OR LOWER(r.fieldName) LIKE :pattern ESCAPE '!')
            ORDER BY r.createdOn DESC
            """)
    Page<ProfileChangeRequest> searchForOrg(
            @Param("orgId") UUID orgId,
            @Param("status") String status,
            @Param("pattern") String pattern,
            Pageable pageable);

    @Query("SELECT r FROM ProfileChangeRequest r " +
            "WHERE r.organizationId = :orgId " +
            "AND (:status = '' OR r.status = :status) " +
            "ORDER BY r.createdOn DESC")
    java.util.List<ProfileChangeRequest> findAllByOrganizationIdAndStatus(
            @Param("orgId") UUID orgId, @Param("status") String status);

    java.util.List<ProfileChangeRequest> findAllByOrganizationIdAndEmpIdAndStatus(
            UUID organizationId, String empId, String status);
}
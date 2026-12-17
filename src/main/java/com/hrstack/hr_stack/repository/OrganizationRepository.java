package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.Organization;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    // Light query used on every request by OrgStatusFilter: reads one column only
    @Query("select o.status from Organization o where o.id = :id")
    Optional<String> findStatusById(@Param("id") UUID id);

    boolean existsByOrgCode(String orgCode);

    long countByStatus(String status);


    @Query("""
            select o from Organization o
            where (:status = '' or o.status = :status)
              and (lower(o.name) like :pattern escape '!'
                   or lower(o.orgCode) like :pattern escape '!')
            """)
    Page<Organization> search(
            @Param("status") String status,
            @Param("pattern") String pattern,
            Pageable pageable);


    @Modifying(flushAutomatically = true)
    @Query("update Organization o set o.lastEmpSeq = o.lastEmpSeq + 1 where o.id = :id")
    int incrementEmpSeq(@Param("id") UUID id);

    @Query("select o.lastEmpSeq from Organization o where o.id = :id")
    Optional<Integer> findLastEmpSeq(@Param("id") UUID id);

    @Query("select o.orgCode from Organization o where o.id = :id")
    Optional<String> findOrgCodeById(@Param("id") UUID id);

    @Query("select count(u) from Employee u where u.role = 'ADMIN'")
    long countTotalAdmins();

    @Query("select count(u) from Employee u where u.organizationId = :orgId and u.role = 'ADMIN'")
    long countAdminsByOrgId(@Param("id") UUID orgId);

    boolean existsByOwnerEmailIgnoreCase(String ownerEmail);
}
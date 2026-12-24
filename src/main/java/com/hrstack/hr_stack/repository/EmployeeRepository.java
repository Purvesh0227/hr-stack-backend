package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.Employee;

import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Collection;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {

    Optional<Employee> findByEmail(String email);

    Optional<Employee> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<Employee> findByRoleIgnoreCase(String role);

    Page<Employee> findByRoleIgnoreCaseAndEmpIdContainingIgnoreCase(
            String role,
            String empId,
            Pageable pageable
    );

    Optional<Employee> findByEmpId(String empId);

    List<Employee> findByStatusIgnoreCase(String status);

    @Query("""
    SELECT e FROM Employee e
    WHERE e.organizationId = :orgId
      AND LOWER(e.role) = LOWER(:role)
      AND (:status = '' OR e.status = :status)
      AND e.createdOn BETWEEN :from AND :to
      AND (
            LOWER(e.empId) LIKE :pattern ESCAPE '!'
         OR LOWER(e.email) LIKE :pattern ESCAPE '!'
         OR LOWER(CONCAT(COALESCE(e.firstName, ''), ' ', COALESCE(e.lastName, ''))) LIKE :pattern ESCAPE '!'
      )
    """)
    Page<Employee> searchByRole(
            @Param("orgId") UUID orgId,
            @Param("role") String role,
            @Param("status") String status,
            @Param("from") long from,
            @Param("to") long to,
            @Param("pattern") String pattern,
            Pageable pageable);


    Optional<Employee> findByGoogleSub(String googleSub);

    // Links Google only if not linked yet. Direct update = no validation or other fields touched.
    @Modifying
    @Transactional
    @Query("update Employee e set e.googleSub = :sub, e.googleLinkedOn = :linkedOn " +
            "where e.id = :id and e.googleSub is null")
    int linkGoogle(@Param("id") UUID id,
                   @Param("sub") String sub,
                   @Param("linkedOn") Long linkedOn);

    boolean existsByMobile(String mobile);

//    for analytics

    long countByStatus(String status);
    long countByRole(String role);
    long countByRoleAndStatus(String role, String status);
    long countByCreatedOnBetween(Long start, Long end);
    long countByRoleAndCreatedOnBetween(String role, Long start, Long end);
    List<Employee> findTop5ByRoleOrderByCreatedOnDesc(String role);

    // One query for a page of companies: [organizationId, adminCount]
    @Query("select e.organizationId, count(e) from Employee e " +
            "where e.organizationId in :orgIds and upper(e.role) = 'ADMIN' " +
            "group by e.organizationId")
    List<Object[]> countAdminsByOrganizationIds(@Param("orgIds") Collection<UUID> orgIds);

    // ----company detail ----
//    long countByOrganizationIdAndRoleIgnoreCase(UUID organizationId, String role);

    List<Employee> findByOrganizationIdAndRoleIgnoreCase(UUID organizationId, String role);

    boolean existsByEmpIdStartingWith(String prefix);

    // ---- analytics scope ----
    long countByOrganizationIdAndRoleIgnoreCase(UUID organizationId, String role);

    long countByOrganizationIdAndRoleIgnoreCaseAndStatusIgnoreCase(
            UUID organizationId, String role, String status);

    long countByOrganizationIdAndRoleIgnoreCaseAndCreatedOnBetween(
            UUID organizationId, String role, Long from, Long to);

    List<Employee> findTop5ByOrganizationIdAndRoleIgnoreCaseOrderByCreatedOnDesc(
            UUID organizationId, String role);

    List<Employee> findByOrganizationIdAndRoleIgnoreCaseAndStatusIgnoreCase(
            UUID organizationId, String role, String status);

    @Modifying
    @Transactional
    @Query("update Employee e set e.panNumber = :v, e.updatedOn = :now where e.empId = :empId")
    int updatePanNumber(@Param("empId") String empId, @Param("v") String v, @Param("now") Long now);

    @Modifying
    @Transactional
    @Query("update Employee e set e.bankAccountNumber = :v, e.updatedOn = :now where e.empId = :empId")
    int updateBankAccountNumber(@Param("empId") String empId, @Param("v") String v, @Param("now") Long now);

    @Modifying
    @Transactional
    @Query("update Employee e set e.bankIfscCode = :v, e.updatedOn = :now where e.empId = :empId")
    int updateBankIfscCode(@Param("empId") String empId, @Param("v") String v, @Param("now") Long now);

    @Modifying
    @Transactional
    @Query("update Employee e set e.bankName = :v, e.updatedOn = :now where e.empId = :empId")
    int updateBankName(@Param("empId") String empId, @Param("v") String v, @Param("now") Long now);
}
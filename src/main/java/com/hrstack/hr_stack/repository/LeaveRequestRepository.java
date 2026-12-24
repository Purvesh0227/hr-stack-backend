package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.LeaveRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, UUID> {

    Optional<LeaveRequest> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByEmpIdAndStatusInAndFromDateLessThanEqualAndToDateGreaterThanEqual(
            String empId, List<String> statuses, LocalDate toDate, LocalDate fromDate);

    List<LeaveRequest> findByEmpIdOrderByCreatedOnDesc(String empId);

    @Query("""
            SELECT r FROM LeaveRequest r
            WHERE r.organizationId = :orgId
              AND (:status = '' OR r.status = :status)
            ORDER BY r.createdOn DESC
            """)
    Page<LeaveRequest> searchForOrg(@Param("orgId") UUID orgId,
                                    @Param("status") String status,
                                    Pageable pageable);

    @Query("""
            SELECT r FROM LeaveRequest r
            WHERE r.empId = :empId
              AND r.organizationId = :orgId
              AND r.status = 'APPROVED'
              AND r.fromDate <= :toDate
              AND r.toDate >= :fromDate
            """)
    List<LeaveRequest> findApprovedInRange(@Param("empId") String empId,
                                           @Param("orgId") UUID orgId,
                                           @Param("fromDate") LocalDate fromDate,
                                           @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT r FROM LeaveRequest r
            WHERE r.organizationId = :orgId
              AND r.status = 'APPROVED'
              AND r.fromDate <= :toDate
              AND r.toDate >= :fromDate
            ORDER BY r.fromDate ASC
            """)
    List<LeaveRequest> findAllApprovedInRangeForOrg(@Param("orgId") UUID orgId,
                                                    @Param("fromDate") LocalDate fromDate,
                                                    @Param("toDate") LocalDate toDate);
}
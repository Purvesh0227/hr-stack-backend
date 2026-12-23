package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.AttendanceCorrectionRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceCorrectionRequestRepository
        extends JpaRepository<AttendanceCorrectionRequest, UUID> {

    boolean existsByEmpIdAndAttendanceDateAndStatus(
            String empId, LocalDate attendanceDate, String status);

    Optional<AttendanceCorrectionRequest> findByIdAndOrganizationId(
            UUID id, UUID organizationId);

    List<AttendanceCorrectionRequest> findByEmpIdOrderByCreatedOnDesc(String empId);

    long countByOrganizationIdAndStatus(UUID organizationId, String status);

    @Query(value = """
            SELECT r FROM AttendanceCorrectionRequest r
            WHERE r.organizationId = :orgId
              AND (:status = '' OR r.status = :status)
              AND ( :pattern = ''
                    OR LOWER(r.empId) LIKE :pattern ESCAPE '!'
                    OR LOWER(r.reason) LIKE :pattern ESCAPE '!' )
            ORDER BY r.createdOn DESC, r.id
            """,
            countQuery = """
            SELECT COUNT(r) FROM AttendanceCorrectionRequest r
            WHERE r.organizationId = :orgId
              AND (:status = '' OR r.status = :status)
              AND ( :pattern = ''
                    OR LOWER(r.empId) LIKE :pattern ESCAPE '!'
                    OR LOWER(r.reason) LIKE :pattern ESCAPE '!' )
            """)
    Page<AttendanceCorrectionRequest> searchForOrg(
            @Param("orgId") UUID orgId,
            @Param("status") String status,
            @Param("pattern") String pattern,
            Pageable pageable);
}
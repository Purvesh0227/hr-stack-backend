package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.Holiday;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HolidayRepository extends JpaRepository<Holiday, UUID> {

    boolean existsByOrganizationIdAndHolidayDate(UUID organizationId, LocalDate holidayDate);

    Optional<Holiday> findByOrganizationIdAndHolidayDate(UUID organizationId, LocalDate holidayDate);

    Optional<Holiday> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<Holiday> findByOrganizationIdAndHolidayDateBetweenOrderByHolidayDateAsc(
            UUID organizationId, LocalDate from, LocalDate to);

    @Query(value = """
            SELECT h FROM Holiday h
            WHERE h.organizationId = :orgId
              AND (:fromDate IS NULL OR h.holidayDate >= :fromDate)
              AND (:toDate   IS NULL OR h.holidayDate <= :toDate)
              AND ( :pattern = '' OR LOWER(h.name) LIKE :pattern ESCAPE '!' )
            ORDER BY h.holidayDate ASC
            """,
            countQuery = """
            SELECT COUNT(h) FROM Holiday h
            WHERE h.organizationId = :orgId
              AND (:fromDate IS NULL OR h.holidayDate >= :fromDate)
              AND (:toDate   IS NULL OR h.holidayDate <= :toDate)
              AND ( :pattern = '' OR LOWER(h.name) LIKE :pattern ESCAPE '!' )
            """)
    Page<Holiday> searchForOrg(
            @Param("orgId") UUID orgId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("pattern") String pattern,
            Pageable pageable);
}
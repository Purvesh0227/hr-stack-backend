package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.SupportTicket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SupportTicketRepository extends JpaRepository<SupportTicket, UUID> {

    // Existing global queries — left in place, unused by admin endpoints after TASK 080
    Page<SupportTicket> findByStatusOrderByCreatedOnDesc(String status, Pageable pageable);
    Page<SupportTicket> findAllByOrderByCreatedOnDesc(Pageable pageable);
    Page<SupportTicket> findByEmployeeIdOrderByCreatedOnDesc(UUID employeeId, Pageable pageable);

    // ---- analytics (already added) ----
    long countByStatus(String status);
    long countByStatusAndPriority(String status, String priority);
    long countByOrganizationIdAndStatus(UUID organizationId, String status);
    long countByOrganizationIdAndStatusAndPriority(UUID organizationId, String status, String priority);

    // ---- TASK 080: org-scoped admin listing ----
    Page<SupportTicket> findByOrganizationIdOrderByCreatedOnDesc(
            UUID organizationId, Pageable pageable);

    Page<SupportTicket> findByOrganizationIdAndStatusOrderByCreatedOnDesc(
            UUID organizationId, String status, Pageable pageable);

    // ---- org-scoped lookup by id ----
    Optional<SupportTicket> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
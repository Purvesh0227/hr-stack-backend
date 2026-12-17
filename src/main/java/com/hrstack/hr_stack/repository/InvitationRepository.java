package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.Invitation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.tokenHash = :hash")
    Optional<Invitation> findByTokenHashForUpdate(@Param("hash") String hash);

    @Query("""
            select count(i) > 0 from Invitation i
            where lower(i.email) = lower(:email)
              and i.usedOn is null
              and i.revokedOn is null
              and i.expiresOn > :now
            """)
    boolean existsLiveByEmail(@Param("email") String email, @Param("now") long now);

    Optional<Invitation> findByIdAndOrganizationId(UUID id, UUID organizationId);

    // Pending employee invites for one company (Pending Invites list)
    @Query("""
            select i from Invitation i
            where i.organizationId = :orgId
              and i.role = 'EMPLOYEE'
              and i.usedOn is null
              and i.revokedOn is null
              and i.expiresOn > :now
            order by i.createdOn desc
            """)
    List<Invitation> findLiveEmployeeInvites(@Param("orgId") UUID orgId, @Param("now") long now);

    // Pending admin invites for one company
    @Query("""
            select i from Invitation i
            where i.organizationId = :orgId
              and i.role = 'ADMIN'
              and i.usedOn is null
              and i.revokedOn is null
              and i.expiresOn > :now
            order by i.createdOn desc
            """)
    List<Invitation> findLiveAdminInvites(@Param("orgId") UUID orgId, @Param("now") long now);
}
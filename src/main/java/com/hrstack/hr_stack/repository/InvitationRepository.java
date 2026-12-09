package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.Invitation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByTokenHash(String tokenHash);

    // Row lock: two people clicking at the same moment cannot both accept
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.tokenHash = :hash")
    Optional<Invitation> findByTokenHashForUpdate(@Param("hash") String hash);

    // True when this email already has an unused, not cancelled, not expired invite
    @Query("""
            select count(i) > 0 from Invitation i
            where lower(i.email) = lower(:email)
              and i.usedOn is null
              and i.revokedOn is null
              and i.expiresOn > :now
            """)
    boolean existsLiveByEmail(@Param("email") String email, @Param("now") long now);
}
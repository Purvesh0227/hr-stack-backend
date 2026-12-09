package com.hrstack.hr_stack.entity;

import jakarta.persistence.*;

import java.util.UUID;

/** One-time email link to join a company. Maps "invitation" (V30 + V32). */
@Entity
@Table(name = "invitation")
public class Invitation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String email;

    // ADMIN or EMPLOYEE
    @Column(nullable = false)
    private String role;

    // SHA-256 of the token. The raw token only exists in the email.
    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    @Column(name = "invited_by")
    private UUID invitedBy;

    @Column(name = "first_name")
    private String firstName;

    @Column(name = "last_name")
    private String lastName;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Long createdOn;

    @Column(name = "expires_on", nullable = false)
    private Long expiresOn;

    // null = not used yet
    @Column(name = "used_on")
    private Long usedOn;

    @Column(name = "revoked_on")
    private Long revokedOn;

    @Column(name = "accepted_user_id")
    private UUID acceptedUserId;

    public Invitation() {
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }

    public UUID getInvitedBy() { return invitedBy; }
    public void setInvitedBy(UUID invitedBy) { this.invitedBy = invitedBy; }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public Long getCreatedOn() { return createdOn; }
    public void setCreatedOn(Long createdOn) { this.createdOn = createdOn; }

    public Long getExpiresOn() { return expiresOn; }
    public void setExpiresOn(Long expiresOn) { this.expiresOn = expiresOn; }

    public Long getUsedOn() { return usedOn; }
    public void setUsedOn(Long usedOn) { this.usedOn = usedOn; }

    public Long getRevokedOn() { return revokedOn; }
    public void setRevokedOn(Long revokedOn) { this.revokedOn = revokedOn; }

    public UUID getAcceptedUserId() { return acceptedUserId; }
    public void setAcceptedUserId(UUID acceptedUserId) { this.acceptedUserId = acceptedUserId; }
}
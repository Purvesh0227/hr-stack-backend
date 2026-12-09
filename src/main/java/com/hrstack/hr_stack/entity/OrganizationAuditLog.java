package com.hrstack.hr_stack.entity;

import jakarta.persistence.*;

import java.util.UUID;

/** History of important company actions. Insert only. Maps "organization_audit_log". */
@Entity
@Table(name = "organization_audit_log")
public class OrganizationAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(nullable = false, updatable = false)
    private String action;

    // Short note only. Never passwords, tokens or document numbers.
    @Column(updatable = false)
    private String details;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Long createdOn;

    public OrganizationAuditLog() {
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public UUID getActorId() { return actorId; }
    public void setActorId(UUID actorId) { this.actorId = actorId; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }

    public Long getCreatedOn() { return createdOn; }
    public void setCreatedOn(Long createdOn) { this.createdOn = createdOn; }
}
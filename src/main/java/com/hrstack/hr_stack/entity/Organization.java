package com.hrstack.hr_stack.entity;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "organization")
public class Organization {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(name = "org_code", nullable = false, unique = true)
    private String orgCode;

    // OrganizationStatus name, stored as text (same style as Employee.status)
    @Column(nullable = false)
    private String status;

    // SELF_REGISTERED or SYSTEM_ADMIN_CREATED
    @Column(nullable = false)
    private String source;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "suspend_reason")
    private String suspendReason;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_on")
    private Long approvedOn;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "owner_first_name")
    private String ownerFirstName;

    @Column(name = "owner_last_name")
    private String ownerLastName;

    @Column(name = "owner_email")
    private String ownerEmail;

    // Employee id counter, used from TASK 078
    @Column(name = "last_emp_seq", nullable = false)
    private int lastEmpSeq = 0;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Long createdOn;

    @Column(name = "updated_on", nullable = false)
    private Long updatedOn;

    @Column(name = "logo_object_key", length = 512)
    private String logoObjectKey;

    @Column(name = "primary_color", length = 7)
    private String primaryColor;

    public Organization() {
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getOrgCode() { return orgCode; }
    public void setOrgCode(String orgCode) { this.orgCode = orgCode; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public String getSuspendReason() { return suspendReason; }
    public void setSuspendReason(String suspendReason) { this.suspendReason = suspendReason; }

    public UUID getApprovedBy() { return approvedBy; }
    public void setApprovedBy(UUID approvedBy) { this.approvedBy = approvedBy; }

    public Long getApprovedOn() { return approvedOn; }
    public void setApprovedOn(Long approvedOn) { this.approvedOn = approvedOn; }

    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }

    public String getOwnerFirstName() {
        return ownerFirstName;
    }

    public void setOwnerFirstName(String ownerFirstName) {
        this.ownerFirstName = ownerFirstName;
    }

    public String getOwnerLastName() {
        return ownerLastName;
    }

    public void setOwnerLastName(String ownerLastName) {
        this.ownerLastName = ownerLastName;
    }

    public String getOwnerEmail() {
        return ownerEmail;
    }

    public void setOwnerEmail(String ownerEmail) {
        this.ownerEmail = ownerEmail;
    }

    public int getLastEmpSeq() { return lastEmpSeq; }
    public void setLastEmpSeq(int lastEmpSeq) { this.lastEmpSeq = lastEmpSeq; }

    public Long getCreatedOn() { return createdOn; }
    public void setCreatedOn(Long createdOn) { this.createdOn = createdOn; }

    public Long getUpdatedOn() { return updatedOn; }
    public void setUpdatedOn(Long updatedOn) { this.updatedOn = updatedOn; }

    public String getLogoObjectKey() {
        return logoObjectKey;
    }

    public void setLogoObjectKey(String logoObjectKey) {
        this.logoObjectKey = logoObjectKey;
    }

    public String getPrimaryColor() {
        return primaryColor;
    }

    public void setPrimaryColor(String primaryColor) {
        this.primaryColor = primaryColor;
    }
}
package com.hrstack.hr_stack.entity;

import jakarta.persistence.*;

import java.util.UUID;

/** Udyam / Shop Act proof of a company. Maps "organization_document" (V30). */
@Entity
@Table(name = "organization_document")
public class OrganizationDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    // UDYAM or SHOP_ACT
    @Column(name = "doc_type", nullable = false)
    private String docType;

    @Column(name = "doc_number", nullable = false)
    private String docNumber;

    @Column(name = "object_key", nullable = false)
    private String objectKey;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    // PENDING, VERIFIED or REJECTED
    @Column(nullable = false)
    private String status = "PENDING";

    private String remark;

    @Column(name = "verified_by")
    private UUID verifiedBy;

    @Column(name = "verified_on")
    private Long verifiedOn;

    @Column(name = "uploaded_on", nullable = false)
    private Long uploadedOn;

    public OrganizationDocument() {
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public String getDocType() { return docType; }
    public void setDocType(String docType) { this.docType = docType; }

    public String getDocNumber() { return docNumber; }
    public void setDocNumber(String docNumber) { this.docNumber = docNumber; }

    public String getObjectKey() { return objectKey; }
    public void setObjectKey(String objectKey) { this.objectKey = objectKey; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public Long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    public UUID getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(UUID verifiedBy) { this.verifiedBy = verifiedBy; }

    public Long getVerifiedOn() { return verifiedOn; }
    public void setVerifiedOn(Long verifiedOn) { this.verifiedOn = verifiedOn; }

    public Long getUploadedOn() { return uploadedOn; }
    public void setUploadedOn(Long uploadedOn) { this.uploadedOn = uploadedOn; }
}
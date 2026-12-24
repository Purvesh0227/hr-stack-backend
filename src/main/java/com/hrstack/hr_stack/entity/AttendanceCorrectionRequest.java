package com.hrstack.hr_stack.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "attendance_correction_requests")
public class AttendanceCorrectionRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "employee_id", nullable = false, updatable = false)
    private UUID employeeId;

    @Column(name = "emp_id", nullable = false, updatable = false)
    private String empId;

    @Column(name = "attendance_uuid")
    private UUID attendanceUuid;

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Column(name = "current_status", nullable = false, length = 20)
    private String currentStatus;

    @Column(name = "requested_status", nullable = false, length = 20)
    private String requestedStatus;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "proof_object_key", length = 512)
    private String proofObjectKey;

    @Column(nullable = false, length = 20)
    private String status = "PENDING"; // PENDING | APPROVED | REJECTED

    @Column(name = "admin_note", columnDefinition = "TEXT")
    private String adminNote;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_on")
    private Long reviewedOn;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Long createdOn;

    @Column(name = "updated_on")
    private Long updatedOn;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public UUID getEmployeeId() { return employeeId; }
    public void setEmployeeId(UUID employeeId) { this.employeeId = employeeId; }

    public String getEmpId() { return empId; }
    public void setEmpId(String empId) { this.empId = empId; }

    public UUID getAttendanceUuid() { return attendanceUuid; }
    public void setAttendanceUuid(UUID attendanceUuid) { this.attendanceUuid = attendanceUuid; }

    public LocalDate getAttendanceDate() { return attendanceDate; }
    public void setAttendanceDate(LocalDate attendanceDate) { this.attendanceDate = attendanceDate; }

    public String getCurrentStatus() { return currentStatus; }
    public void setCurrentStatus(String currentStatus) { this.currentStatus = currentStatus; }

    public String getRequestedStatus() { return requestedStatus; }
    public void setRequestedStatus(String requestedStatus) { this.requestedStatus = requestedStatus; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getProofObjectKey() { return proofObjectKey; }
    public void setProofObjectKey(String proofObjectKey) { this.proofObjectKey = proofObjectKey; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getAdminNote() { return adminNote; }
    public void setAdminNote(String adminNote) { this.adminNote = adminNote; }

    public UUID getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(UUID reviewedBy) { this.reviewedBy = reviewedBy; }

    public Long getReviewedOn() { return reviewedOn; }
    public void setReviewedOn(Long reviewedOn) { this.reviewedOn = reviewedOn; }

    public Long getCreatedOn() { return createdOn; }
    public void setCreatedOn(Long createdOn) { this.createdOn = createdOn; }

    public Long getUpdatedOn() { return updatedOn; }
    public void setUpdatedOn(Long updatedOn) { this.updatedOn = updatedOn; }
}
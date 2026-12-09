package com.hrstack.hr_stack.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "attendance")
public class Attendance {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID uuid;

    @Column(name = "emp_id", nullable = false)
    private String empId;


    @Column(name = "marked_on", nullable = false)
    private Long markedOn;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false, length = 10)
    private String method = "OTP";

    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "attendance_date")
    private LocalDate attendanceDate;

    @Column(name = "organization_id", nullable = false, updatable=false)
    private UUID organizationId;

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public Attendance() {
    }

    public UUID getUuid() {
        return uuid;
    }

    public void setUuid(UUID uuid) {
        this.uuid = uuid;
    }

    public String getEmpId() {
        return empId;
    }

    public void setEmpId(String empId) {
        this.empId = empId;
    }

    public Long getMarkedOn() {
        return markedOn;
    }

    public void setMarkedOn(Long markedOn) {
        this.markedOn = markedOn;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }

    public UUID getSessionId() { return sessionId; }
    public void setSessionId(UUID sessionId) { this.sessionId = sessionId; }

    public LocalDate getAttendanceDate() { return attendanceDate; }
    public void setAttendanceDate(LocalDate attendanceDate) { this.attendanceDate = attendanceDate; }
}
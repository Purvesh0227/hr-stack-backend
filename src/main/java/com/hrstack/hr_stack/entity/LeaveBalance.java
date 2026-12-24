package com.hrstack.hr_stack.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "leave_balances",
        uniqueConstraints = @UniqueConstraint(columnNames = {"employee_id", "year", "leave_type"}))
public class LeaveBalance {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "employee_id", nullable = false, updatable = false)
    private UUID employeeId;

    @Column(name = "emp_id", nullable = false, updatable = false)
    private String empId;

    @Column(nullable = false)
    private int year;

    @Column(name = "leave_type", nullable = false, length = 20)
    private String leaveType;

    @Column(nullable = false)
    private int allocated;

    @Column(nullable = false)
    private int used = 0;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getEmployeeId() { return employeeId; }
    public void setEmployeeId(UUID employeeId) { this.employeeId = employeeId; }
    public String getEmpId() { return empId; }
    public void setEmpId(String empId) { this.empId = empId; }
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    public String getLeaveType() { return leaveType; }
    public void setLeaveType(String leaveType) { this.leaveType = leaveType; }
    public int getAllocated() { return allocated; }
    public void setAllocated(int allocated) { this.allocated = allocated; }
    public int getUsed() { return used; }
    public void setUsed(int used) { this.used = used; }
}
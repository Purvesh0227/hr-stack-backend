package com.hrstack.hr_stack.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "leave_types")
public class LeaveType {
    @Id
    @Column(length = 20)
    private String code;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(name = "default_annual_days", nullable = false)
    private int defaultAnnualDays;

    @Column(nullable = false)
    private boolean paid;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getDefaultAnnualDays() { return defaultAnnualDays; }
    public void setDefaultAnnualDays(int defaultAnnualDays) { this.defaultAnnualDays = defaultAnnualDays; }
    public boolean isPaid() { return paid; }
    public void setPaid(boolean paid) { this.paid = paid; }
}
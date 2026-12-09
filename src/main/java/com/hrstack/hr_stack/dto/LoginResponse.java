package com.hrstack.hr_stack.dto;

import com.hrstack.hr_stack.entity.Employee;

public class LoginResponse {
    private String token;
    private Employee employee;
    private String organizationName;
    private String organizationStatus;

    public LoginResponse() {
    }

    public LoginResponse(String token, Employee employee) {
        this.token = token;
        this.employee = employee;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public Employee getEmployee() {
        return employee;
    }

    public void setEmployee(Employee employee) {
        this.employee = employee;
    }

    public String getOrganizationName() {
        return organizationName;
    }

    public void setOrganizationName(String organizationName) {
        this.organizationName = organizationName;
    }

    public String getOrganizationStatus() {
        return organizationStatus;
    }

    public void setOrganizationStatus(String organizationStatus) {
        this.organizationStatus = organizationStatus;
    }
}

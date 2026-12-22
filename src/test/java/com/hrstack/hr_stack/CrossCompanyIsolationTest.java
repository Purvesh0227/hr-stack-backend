package com.hrstack.hr_stack;

import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.enums.EmployeeStatus;
import com.hrstack.hr_stack.enums.OrganizationStatus;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.Roles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TASK 080 — proves that an admin of company A cannot touch company B's data.
 * Real services + real DB (test DB), only the authentication principal is mocked.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Cross-company isolation")
class CrossCompanyIsolationTest {

    // Unique 10-digit mobile per user — the users.mobile column has a UNIQUE constraint.
    // Start at 9,000,000,000 and increment on every save.
    private static final AtomicLong MOBILE_SEQ = new AtomicLong(9_000_000_000L);

    @Autowired private MockMvc mockMvc;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private Organization orgA;
    private Organization orgB;
    private Employee adminA;
    private Employee adminB;
    private Employee empA;
    private Employee empB;

    @BeforeEach
    void seedTwoCompanies() {

        // Clean up leftover test data from previous runs so the unique
        // users_mobile_key constraint does not collide on re-runs.
        employeeRepository.deleteAll(
                employeeRepository.findAll().stream()
                        .filter(e -> e.getEmail() != null
                                && e.getEmail().endsWith("@test.local"))
                        .toList()
        );
        organizationRepository.deleteAll(
                organizationRepository.findAll().stream()
                        .filter(o -> o.getName() != null
                                && o.getName().startsWith("Test Company"))
                        .toList()
        );

        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        orgA = new Organization();
        orgA.setName("Test Company A " + suffix);
        orgA.setOrgCode("A" + suffix);
        orgA.setStatus(OrganizationStatus.ACTIVE.name());
        orgA.setSource("SYSTEM_ADMIN_CREATED");
        orgA.setCreatedOn(System.currentTimeMillis());
        orgA.setUpdatedOn(System.currentTimeMillis());
        orgA = organizationRepository.save(orgA);

        orgB = new Organization();
        orgB.setName("Test Company B " + suffix);
        orgB.setOrgCode("B" + suffix);
        orgB.setStatus(OrganizationStatus.ACTIVE.name());
        orgB.setSource("SYSTEM_ADMIN_CREATED");
        orgB.setCreatedOn(System.currentTimeMillis());
        orgB.setUpdatedOn(System.currentTimeMillis());
        orgB = organizationRepository.save(orgB);

        String pwd = passwordEncoder.encode("Test@1234");

        adminA = saveUser("adminA-" + suffix + "@test.local", "A", "Admin", "A" + suffix + "_2026_001", Roles.ADMIN, orgA, pwd);
        adminB = saveUser("adminB-" + suffix + "@test.local", "B", "Admin", "B" + suffix + "_2026_001", Roles.ADMIN, orgB, pwd);
        empA   = saveUser("empA-"   + suffix + "@test.local", "A", "Emp",   "A" + suffix + "_2026_002", Roles.EMPLOYEE, orgA, pwd);
        empB   = saveUser("empB-"   + suffix + "@test.local", "B", "Emp",   "B" + suffix + "_2026_002", Roles.EMPLOYEE, orgB, pwd);
    }

    private Employee saveUser(String email, String first, String last, String empId,
                              String role, Organization org, String hashedPwd) {
        Employee e = new Employee();
        e.setEmail(email);
        e.setFirstName(first);
        e.setLastName(last);
        e.setEmpId(empId);
        e.setRole(role);
        e.setOrganizationId(org.getId());
        e.setPassword(hashedPwd);
        // Globally unique 10-digit mobile, always increments across runs.
        e.setMobile(String.valueOf(MOBILE_SEQ.incrementAndGet()));
        e.setStatus(EmployeeStatus.ACTIVE.name());
        e.setTwoFactorEnabled(false);
        e.setCreatedOn(System.currentTimeMillis());
        e.setUpdatedOn(System.currentTimeMillis());
        return employeeRepository.save(e);
    }

    // ============================================================
    // Employee per-id endpoints (Group 6)
    // ============================================================

    @Test
    @DisplayName("GET /employee/{uuid} — admin A cannot read employee B")
    void adminA_cannotReadEmployeeB() throws Exception {
        mockMvc.perform(get("/employee/{uuid}", empB.getId())
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /employee/{uuid} — admin A reads employee A (positive case)")
    void adminA_canReadEmployeeA() throws Exception {
        mockMvc.perform(get("/employee/{uuid}", empA.getId())
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("PUT /employee/{uuid} — admin A cannot edit employee B")
    void adminA_cannotEditEmployeeB() throws Exception {
        mockMvc.perform(put("/employee/{uuid}", empB.getId())
                        .contentType("application/json")
                        .content("""
                                {"firstName":"Hacked","lastName":"X","mobile":"9999999999"}
                                """)
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("DELETE /employee/{uuid} — admin A cannot delete employee B")
    void adminA_cannotDeleteEmployeeB() throws Exception {
        mockMvc.perform(delete("/employee/{uuid}", empB.getId())
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PATCH /employee/{uuid}/activate — admin A cannot activate employee B")
    void adminA_cannotActivateEmployeeB() throws Exception {
        mockMvc.perform(patch("/employee/{uuid}/activate", empB.getId())
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PATCH /employee/{uuid}/request-documents — admin A cannot touch employee B")
    void adminA_cannotRequestDocumentsForEmployeeB() throws Exception {
        mockMvc.perform(patch("/employee/{uuid}/request-documents", empB.getId())
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /employee/email/{email} — admin A cannot read employee B by email")
    void adminA_cannotReadEmployeeBByEmail() throws Exception {
        mockMvc.perform(get("/employee/email/{email}", empB.getEmail())
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    // ============================================================
    // Salary per-id (Group 2)
    // ============================================================

    @Test
    @DisplayName("GET /employee/salary/structure/{empId} — admin A cannot read B's structure")
    void adminA_cannotReadStructureOfB() throws Exception {
        mockMvc.perform(get("/employee/salary/structure/{empId}", empB.getEmpId())
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /employee/salary/generate — admin A cannot generate salary for B's employee")
    void adminA_cannotGenerateSalaryForB() throws Exception {
        mockMvc.perform(post("/employee/salary/generate")
                        .param("empId", empB.getEmpId())
                        .param("month", "1")
                        .param("year", "2025")
                        .with(user(adminA.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }
}
package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.AttendanceCorrectionDtos.CorrectionResponse;
import com.hrstack.hr_stack.dto.AttendanceCorrectionDtos.PendingCountResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.JwtService;
import com.hrstack.hr_stack.service.AttendanceCorrectionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = AttendanceCorrectionController.class)
class AttendanceCorrectionControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AttendanceCorrectionService service;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private EmployeeRepository employeeRepository;
    @MockitoBean private OrganizationRepository organizationRepository;

    private static CorrectionResponse sample() {
        return new CorrectionResponse(
                UUID.randomUUID(), "EMP001", "Emp One", null,
                LocalDate.now().minusDays(1), "ABSENT", "PRESENT",
                "I was there", null, "PENDING", null, 1L, null);
    }

    @Test
    @WithMockUser(username = "emp@example.com", roles = "EMPLOYEE")
    void submit_returns200() throws Exception {
        when(service.submit(eq("emp@example.com"), any())).thenReturn(sample());

        mockMvc.perform(post("/employee/attendance/corrections")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attendanceDate\":\"2026-12-20\",\"requestedStatus\":\"PRESENT\",\"reason\":\"I was there\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @WithMockUser(username = "emp@example.com", roles = "EMPLOYEE")
    void mine_returns200() throws Exception {
        when(service.listMine("emp@example.com")).thenReturn(List.of(sample()));

        mockMvc.perform(get("/employee/attendance/corrections/mine"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].empId").value("EMP001"));
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void listForAdmin_returns200() throws Exception {
        when(service.listForOrg(eq("admin@example.com"), anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(PageResponse.from(new PageImpl<>(List.of(sample()))));

        mockMvc.perform(get("/employee/attendance/corrections")
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("PENDING"));
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void pendingCount_returns200() throws Exception {
        when(service.pendingCount("admin@example.com"))
                .thenReturn(new PendingCountResponse(3));

        mockMvc.perform(get("/employee/attendance/corrections/pending-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(3));
    }

    @Test
    void submit_withoutAuth_isRejected() throws Exception {
        mockMvc.perform(post("/employee/attendance/corrections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError());
    }
}
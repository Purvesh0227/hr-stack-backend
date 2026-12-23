package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.HolidayDtos.HolidayRequest;
import com.hrstack.hr_stack.dto.HolidayDtos.HolidayResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.JwtService;
import com.hrstack.hr_stack.service.HolidayService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = HolidayController.class)
class HolidayControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private HolidayService holidayService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private EmployeeRepository employeeRepository;
    @MockitoBean private OrganizationRepository organizationRepository;

    private static HolidayResponse sample() {
        return new HolidayResponse(
                UUID.randomUUID(), UUID.randomUUID(),
                LocalDate.of(2026, 1, 26), "Republic Day",
                UUID.randomUUID(), 1L, null);
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void create_validRequest_returns200() throws Exception {
        when(holidayService.create(eq("admin@example.com"), any(HolidayRequest.class)))
                .thenReturn(sample());

        mockMvc.perform(post("/employee/holidays")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"holidayDate\":\"2026-01-26\",\"name\":\"Republic Day\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Republic Day"))
                .andExpect(jsonPath("$.holidayDate").value("2026-01-26"));
    }

    @Test
    @WithMockUser(username = "emp@example.com", roles = "EMPLOYEE")
    void create_employeeCallsService_serviceThrowsAccessDenied() throws Exception {
        // In @WebMvcTest, method security (@PreAuthorize) is not active.
        // Real 403 is verified in SecurityAuthorizationTest (full @SpringBootTest).
        when(holidayService.create(eq("emp@example.com"), any(HolidayRequest.class)))
                .thenThrow(new com.hrstack.hr_stack.exception.AccessDeniedException(
                        "Access denied. You are not Admin"));

        mockMvc.perform(post("/employee/holidays")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"holidayDate\":\"2026-01-26\",\"name\":\"Republic Day\"}"))
                .andExpect(status().is4xxClientError());

        verify(holidayService).create(eq("emp@example.com"), any(HolidayRequest.class));
    }

    @Test
    @WithMockUser(username = "emp@example.com", roles = "EMPLOYEE")
    void list_employeeCanRead() throws Exception {
        when(holidayService.list(eq("emp@example.com"), any(), any(), eq(""), eq(0), eq(10)))
                .thenReturn(PageResponse.from(new PageImpl<>(List.of(sample()))));

        mockMvc.perform(get("/employee/holidays"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Republic Day"));
    }

    @Test
    @WithMockUser(username = "emp@example.com", roles = "EMPLOYEE")
    void upcoming_employeeCanRead() throws Exception {
        when(holidayService.upcoming("emp@example.com", 5)).thenReturn(List.of(sample()));

        mockMvc.perform(get("/employee/holidays/upcoming").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Republic Day"));
    }

    @Test
    void list_withoutAuthentication_isRejected() throws Exception {
        mockMvc.perform(get("/employee/holidays"))
                .andExpect(status().is4xxClientError());
    }
}
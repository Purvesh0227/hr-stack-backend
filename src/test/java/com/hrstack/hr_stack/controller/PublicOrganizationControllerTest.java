package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.RegisterOrganizationResponse;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.service.OrganizationSelfRegisterService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("PublicOrganizationController (public self-register)")
class PublicOrganizationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrganizationSelfRegisterService service;

    private static MockMultipartFile pdf(String name) {
        return new MockMultipartFile("file", name, "application/pdf",
                new byte[]{0x25, 0x50, 0x44, 0x46, 0x0A});
    }

    @Test
    @DisplayName("POST /public/organization/register is public (no auth) and returns 201 on success")
    void publicEndpointWorks() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.register(any(), anyString())).thenReturn(
                new RegisterOrganizationResponse(id, "Demo Self Co",
                        "PENDING_APPROVAL", "submitted"));

        mockMvc.perform(multipart("/public/organization/register")
                        .file(pdf("udyam.pdf"))
                        .file(pdf("shop-act.pdf"))
                        .param("orgName", "Demo Self Co")
                        .param("ownerFirstName", "Owner")
                        .param("ownerLastName", "One")
                        .param("ownerEmail", "owner@demo-self.test")
                        .param("udyamNumber", "UDYAM-XYZ")
                        .param("shopActNumber", "SHOP-XYZ"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizationId").value(id.toString()))
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));
    }

    @Test
    @DisplayName("duplicate email -> 400 with error message")
    void duplicateEmail() throws Exception {
        when(service.register(any(), anyString()))
                .thenThrow(new BadRequestException("A company is already registered with this email."));

        mockMvc.perform(multipart("/public/organization/register")
                        .file(pdf("udyam.pdf"))
                        .file(pdf("shop-act.pdf"))
                        .param("orgName", "Demo Self Co")
                        .param("ownerFirstName", "Owner")
                        .param("ownerLastName", "One")
                        .param("ownerEmail", "taken@demo-self.test")
                        .param("udyamNumber", "UDYAM-XYZ")
                        .param("shopActNumber", "SHOP-XYZ"))
                .andExpect(status().isBadRequest());
    }

}
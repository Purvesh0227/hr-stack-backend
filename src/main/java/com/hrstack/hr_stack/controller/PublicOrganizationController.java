package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.RegisterOrganizationRequest;
import com.hrstack.hr_stack.dto.RegisterOrganizationResponse;
import com.hrstack.hr_stack.service.OrganizationSelfRegisterService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public: a company registers itself and waits for system admin approval.
 * No authentication required.
 */
@RestController
@RequestMapping("/public/organization")
@Tag(name = "Public Organization Registration")
public class PublicOrganizationController {

    private final OrganizationSelfRegisterService service;

    public PublicOrganizationController(OrganizationSelfRegisterService service) {
        this.service = service;
    }

    @PostMapping(
            value = "/register",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<RegisterOrganizationResponse> register(
            @Valid @ModelAttribute RegisterOrganizationRequest request,
            HttpServletRequest http) {

        RegisterOrganizationResponse response = service.register(request, clientIp(http));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    private String clientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) {
            // first entry is the real client
            int comma = xf.indexOf(',');
            return (comma > 0 ? xf.substring(0, comma) : xf).trim();
        }
        return request.getRemoteAddr();
    }
}
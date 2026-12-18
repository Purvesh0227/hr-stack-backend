package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.CreateOrganizationRequest;
import com.hrstack.hr_stack.dto.OrganizationListItem;
import com.hrstack.hr_stack.dto.OrganizationMeResponse;
import com.hrstack.hr_stack.dto.OrganizationStatsResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.service.OrganizationService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.hrstack.hr_stack.dto.RenameOrganizationRequest;
import org.springframework.web.bind.annotation.PatchMapping;

@RestController
@RequestMapping("/organization")
@Tag(name = "Organization")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    // Any logged-in user. Still allowed while the company is pending,
    // rejected or suspended (see OrgStatusFilter), so the status page works.
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me")
    public ResponseEntity<OrganizationMeResponse> getMyOrganization(
            Authentication authentication) {

        return ResponseEntity.ok(
                organizationService.getMyOrganization(authentication.getName()));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/me")
    public ResponseEntity<OrganizationMeResponse> renameMyOrganization(
            Authentication authentication,
            @Valid @RequestBody RenameOrganizationRequest request) {

        return ResponseEntity.ok(
                organizationService.renameMyOrganization(authentication.getName(), request));
    }

    // ---------------- System admin only ----------------

    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @GetMapping("/stats")
    public ResponseEntity<OrganizationStatsResponse> getStats() {
        return ResponseEntity.ok(organizationService.getStats());
    }

    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @GetMapping
    public ResponseEntity<PageResponse<OrganizationListItem>> list(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        return ResponseEntity.ok(
                organizationService.listOrganizations(search, status, page, size));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @PostMapping
    public ResponseEntity<OrganizationListItem> create(
            @Valid @RequestBody CreateOrganizationRequest request,
            Authentication authentication) {

        return ResponseEntity.status(HttpStatus.CREATED).body(
                organizationService.createOrganization(request, authentication.getName()));
    }
}
package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.InviteAdminRequest;
import com.hrstack.hr_stack.dto.OrganizationAuditItem;
import com.hrstack.hr_stack.dto.OrganizationDetailResponse;
import com.hrstack.hr_stack.dto.ReasonRequest;
import com.hrstack.hr_stack.dto.DocumentViewUrlResponse;
import com.hrstack.hr_stack.service.OrganizationDocumentService;
import com.hrstack.hr_stack.service.OrganizationManageService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** System admin only: company detail, documents, approval and actions. */
@RestController
@RequestMapping("/organization")
@Tag(name = "Organization Management")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
public class OrganizationManageController {

    private final OrganizationManageService manageService;
    private final OrganizationDocumentService documentService;

    public OrganizationManageController(OrganizationManageService manageService,
                                        OrganizationDocumentService documentService) {
        this.manageService = manageService;
        this.documentService = documentService;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{id}")
    public ResponseEntity<OrganizationDetailResponse> detail(@PathVariable UUID id) {
        return ResponseEntity.ok(manageService.getDetail(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{id}/audit-log")
    public ResponseEntity<List<OrganizationAuditItem>> auditLog(@PathVariable UUID id) {
        return ResponseEntity.ok(manageService.getAuditLog(id));
    }

    // ---------- documents ----------

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<OrganizationDetailResponse> uploadDocument(
            @PathVariable UUID id,
            @RequestParam String docType,
            @RequestParam String docNumber,
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {

        UUID actor = manageService.actorId(authentication.getName());
        documentService.upload(id, docType, docNumber, file, actor);
        return ResponseEntity.ok(manageService.getDetail(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{id}/documents/{docType}/view-url")
    public ResponseEntity<DocumentViewUrlResponse> viewDocument(
            @PathVariable UUID id,
            @PathVariable String docType,
            Authentication authentication) {

        UUID actor = manageService.actorId(authentication.getName());
        return ResponseEntity.ok(documentService.viewUrl(id, docType, actor));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/{id}/documents/{docType}/verify")
    public ResponseEntity<OrganizationDetailResponse> verifyDocument(
            @PathVariable UUID id,
            @PathVariable String docType,
            Authentication authentication) {

        UUID actor = manageService.actorId(authentication.getName());
        documentService.verify(id, docType, actor);
        return ResponseEntity.ok(manageService.getDetail(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/{id}/documents/{docType}/reject")
    public ResponseEntity<OrganizationDetailResponse> rejectDocument(
            @PathVariable UUID id,
            @PathVariable String docType,
            @Valid @RequestBody ReasonRequest request,
            Authentication authentication) {

        UUID actor = manageService.actorId(authentication.getName());
        documentService.reject(id, docType, request.reason().trim(), actor);
        return ResponseEntity.ok(manageService.getDetail(id));
    }

    // ---------- company status ----------

    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/{id}/approve")
    public ResponseEntity<OrganizationDetailResponse> approve(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(manageService.approve(
                id, manageService.actorId(authentication.getName())));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/{id}/reject")
    public ResponseEntity<OrganizationDetailResponse> reject(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(manageService.reject(
                id, request.reason().trim(), manageService.actorId(authentication.getName())));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/{id}/suspend")
    public ResponseEntity<OrganizationDetailResponse> suspend(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(manageService.suspend(
                id, request.reason().trim(), manageService.actorId(authentication.getName())));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/{id}/activate")
    public ResponseEntity<OrganizationDetailResponse> activate(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(manageService.activate(
                id, manageService.actorId(authentication.getName())));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/{id}/regenerate-code")
    public ResponseEntity<OrganizationDetailResponse> regenerateCode(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(manageService.regenerateCode(
                id, manageService.actorId(authentication.getName())));
    }

    // ---------- admins ----------

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{id}/admins/invite")
    public ResponseEntity<OrganizationDetailResponse> inviteAdmin(
            @PathVariable UUID id,
            @Valid @RequestBody InviteAdminRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(manageService.inviteAdmin(
                id, request, manageService.actorId(authentication.getName())));
    }
}
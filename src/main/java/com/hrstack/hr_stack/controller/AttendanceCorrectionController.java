package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.AttendanceCorrectionDtos.*;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.service.AttendanceCorrectionService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/employee/attendance/corrections")
@Tag(name = "Attendance Corrections")
@SecurityRequirement(name = "bearerAuth")
public class AttendanceCorrectionController {

    private final AttendanceCorrectionService service;

    public AttendanceCorrectionController(AttendanceCorrectionService service) {
        this.service = service;
    }

    // ---------- Employee ----------

    @PreAuthorize("hasRole('EMPLOYEE')")
    @GetMapping("/upload-url")
    public ResponseEntity<Map<String, String>> uploadUrl(
            Authentication authentication,
            @RequestParam String fileName,
            @RequestParam String contentType) {

        return ResponseEntity.ok(Map.of(
                "uploadUrl",
                service.createProofUploadUrl(authentication.getName(), fileName, contentType)));
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    @PostMapping
    public ResponseEntity<CorrectionResponse> submit(
            Authentication authentication,
            @RequestBody CreateCorrectionRequest request) {

        return ResponseEntity.ok(service.submit(authentication.getName(), request));
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    @GetMapping("/mine")
    public ResponseEntity<List<CorrectionResponse>> mine(
            Authentication authentication) {

        return ResponseEntity.ok(service.listMine(authentication.getName()));
    }

    // ---------- Admin ----------

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<PageResponse<CorrectionResponse>> list(
            Authentication authentication,
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        return ResponseEntity.ok(service.listForOrg(
                authentication.getName(), status, search, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/pending-count")
    public ResponseEntity<PendingCountResponse> pendingCount(
            Authentication authentication) {

        return ResponseEntity.ok(service.pendingCount(authentication.getName()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/approve")
    public ResponseEntity<CorrectionResponse> approve(
            Authentication authentication,
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewCorrectionRequest request) {

        return ResponseEntity.ok(service.approve(authentication.getName(), id,
                request != null ? request : new ReviewCorrectionRequest(null)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/reject")
    public ResponseEntity<CorrectionResponse> reject(
            Authentication authentication,
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewCorrectionRequest request) {

        return ResponseEntity.ok(service.reject(authentication.getName(), id,
                request != null ? request : new ReviewCorrectionRequest(null)));
    }
}
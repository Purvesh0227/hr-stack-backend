package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.BulkDtos.BulkInviteResult;
import com.hrstack.hr_stack.dto.BulkDtos.BulkSalaryResult;
import com.hrstack.hr_stack.service.BulkService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/employee/bulk")
@Tag(name = "Bulk Operations")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
public class BulkController {

    private final BulkService bulkService;

    public BulkController(BulkService bulkService) {
        this.bulkService = bulkService;
    }

    @GetMapping("/invite/template")
    public ResponseEntity<byte[]> employeeTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=employees-template.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(bulkService.employeeTemplateCsv().getBytes());
    }

    @GetMapping("/invite/admin/template")
    public ResponseEntity<byte[]> adminTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=admins-template.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(bulkService.adminTemplateCsv().getBytes());
    }

    @PostMapping(value = "/invite/validate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BulkInviteResult> validateEmployees(
            Authentication auth,
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(bulkService.bulkInviteEmployees(
                auth.getName(), file.getInputStream()));
    }

    @PostMapping(value = "/invite/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BulkInviteResult> importEmployees(
            Authentication auth,
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(bulkService.bulkInviteEmployeesImport(
                auth.getName(), file.getInputStream()));
    }

    @PostMapping(value = "/invite/admin/validate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BulkInviteResult> validateAdmins(
            Authentication auth,
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(bulkService.bulkInviteEmployees(
                auth.getName(), file.getInputStream()));
    }

    @PostMapping(value = "/invite/admin/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BulkInviteResult> importAdmins(
            Authentication auth,
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(bulkService.bulkInviteAdminsImport(
                auth.getName(), file.getInputStream()));
    }

    @PostMapping("/salary/generate")
    public ResponseEntity<BulkSalaryResult> bulkSalary(
            Authentication auth,
            @RequestParam int month,
            @RequestParam int year) {
        return ResponseEntity.ok(bulkService.bulkGenerateSalary(
                auth.getName(), month, year));
    }
}
package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.PayrollReportDtos.PayrollReportResponse;
import com.hrstack.hr_stack.service.PayrollReportService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/employee/salary/reports")
@Tag(name = "Payroll Reports")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
public class PayrollReportController {

    private final PayrollReportService service;

    public PayrollReportController(PayrollReportService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<PayrollReportResponse> report(
            Authentication auth,
            @RequestParam int month,
            @RequestParam int year) {
        return ResponseEntity.ok(service.buildReport(auth.getName(), month, year));
    }

    @GetMapping("/csv/disbursement")
    public ResponseEntity<byte[]> disbursementCsv(
            Authentication auth,
            @RequestParam int month,
            @RequestParam int year) {
        String csv = service.exportDisbursementCsv(auth.getName(), month, year);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=payroll-disbursement-" + year + "-" + month + ".csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/csv/deductions")
    public ResponseEntity<byte[]> deductionsCsv(
            Authentication auth,
            @RequestParam int month,
            @RequestParam int year) {
        String csv = service.exportDeductionCsv(auth.getName(), month, year);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=payroll-deductions-" + year + "-" + month + ".csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
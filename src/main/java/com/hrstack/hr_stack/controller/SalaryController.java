package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.SalarySlip;
import com.hrstack.hr_stack.entity.SalaryStructure;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.service.SalaryCalculationService;
import com.hrstack.hr_stack.service.SalaryFileStorageService;
import com.hrstack.hr_stack.service.SalaryStructureService;
import com.hrstack.hr_stack.service.TempToPermanentStorageService;
import com.hrstack.hr_stack.util.SalaryObjectKeyUtil;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/employee/salary")
@Tag(name = "Salary")
@SecurityRequirement(name = "bearerAuth")
public class SalaryController {

    private final SalaryCalculationService salaryCalculationService;
    private final SalaryStructureService salaryStructureService;
    private final SalaryFileStorageService salaryFileStorageService;
    private final TempToPermanentStorageService tempToPermanentStorageService;
    private final EmployeeRepository employeeRepository;

    public SalaryController(
            SalaryCalculationService salaryCalculationService,
            SalaryStructureService salaryStructureService,
            SalaryFileStorageService salaryFileStorageService,
            TempToPermanentStorageService tempToPermanentStorageService,
            EmployeeRepository employeeRepository) {
        this.salaryCalculationService = salaryCalculationService;
        this.salaryStructureService = salaryStructureService;
        this.salaryFileStorageService = salaryFileStorageService;
        this.tempToPermanentStorageService = tempToPermanentStorageService;
        this.employeeRepository = employeeRepository;
    }

    @PostMapping("/structure")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SalaryStructure> createOrUpdateSalaryStructure(
            @RequestBody SalaryStructure salaryStructure) {
        return ResponseEntity.ok(
                salaryStructureService.createOrUpdateSalaryStructure(salaryStructure));
    }

    @GetMapping("/structure/{empId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SalaryStructure> getSalaryStructure(@PathVariable String empId) {
        return ResponseEntity.ok(salaryStructureService.getSalaryStructure(empId));
    }

    @PostMapping("/generate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SalarySlip> generateSalary(
            @RequestParam String empId,
            @RequestParam int month,
            @RequestParam int year) {
        return ResponseEntity.ok(salaryCalculationService.generateSalary(empId, month, year));
    }

    @PostMapping("/replace")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SalarySlip> replaceSalarySlip(
            @RequestParam String empId,
            @RequestParam int month,
            @RequestParam int year,
            @RequestParam String tempObjectKey,
            Authentication authentication) {

        // TASK 080: admin must own the employee
        enforceOrgForAdmin(authentication, empId);

        SalarySlip salarySlip = salaryCalculationService.getSalarySlip(empId, month, year);
        String permanentObjectKey = SalaryObjectKeyUtil.buildSalarySlipObjectKey(empId, month, year);

        tempToPermanentStorageService.replaceSalarySlip(
                tempObjectKey, permanentObjectKey, salarySlip.getGeneratedAt());

        salarySlip.setPdfObjectKey(permanentObjectKey);
        SalarySlip updated = salaryCalculationService.updateSalarySlip(salarySlip);
        salaryCalculationService.notifySalarySlipReplaced(updated);
        return ResponseEntity.ok(updated);
    }

    @GetMapping("/download")
    @PreAuthorize("hasRole('ADMIN') or " +
            "(hasRole('EMPLOYEE') and @employeeSecurity.isOwnEmpId(#empId, authentication))")
    public ResponseEntity<byte[]> downloadSalarySlip(
            @RequestParam String empId,
            @RequestParam int month,
            @RequestParam int year,
            Authentication authentication) {

        enforceOrgIfAdmin(authentication, empId);

        SalarySlip salarySlip = salaryCalculationService.getSalarySlip(empId, month, year);
        byte[] pdfBytes = salaryFileStorageService
                .downloadSalarySlipFromEitherBucket(salarySlip.getPdfObjectKey());

        return ResponseEntity.ok()
                .header("Content-Disposition",
                        "attachment; filename=salary-slip-" + empId + "-" + month + "-" + year + ".pdf")
                .header("Content-Type", "application/pdf")
                .body(pdfBytes);
    }

    @GetMapping("/view")
    @PreAuthorize("hasRole('ADMIN') or hasRole('EMPLOYEE')")
    public ResponseEntity<PageResponse<SalarySlip>> viewSalarySlips(
            Authentication authentication,
            @RequestParam(defaultValue = "MY") String scope,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        return ResponseEntity.ok(
                salaryCalculationService.viewSalarySlips(
                        authentication.getName(),
                        scope, search, month, year, page, size));
    }

    @GetMapping("/{empId}/salary-slip/url")
    @PreAuthorize("hasRole('ADMIN') or " +
            "(hasRole('EMPLOYEE') and @employeeSecurity.isOwnEmpId(#empId, authentication))")
    public ResponseEntity<String> getSalarySlipUrl(
            @PathVariable String empId,
            @RequestParam int month,
            @RequestParam int year,
            Authentication authentication) {

        enforceOrgIfAdmin(authentication, empId);

        SalarySlip salarySlip = salaryCalculationService.getSalarySlip(empId, month, year);
        String signedUrl = salaryFileStorageService
                .getSalarySlipSignedUrlFromEitherBucket(salarySlip.getPdfObjectKey());
        return ResponseEntity.ok(signedUrl);
    }

    // ---------------- TASK 080 helpers ----------------

    /** Admin must own the target employee; only enforced when the caller is ADMIN. */
    private void enforceOrgIfAdmin(Authentication auth, String empId) {
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (isAdmin) {
            enforceOrgForAdmin(auth, empId);
        }
    }

    private void enforceOrgForAdmin(Authentication auth, String empId) {
        Employee admin = employeeRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Employee target = employeeRepository.findByEmpId(empId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + empId));
        UUID orgId = admin.getOrganizationId();
        if (orgId == null || !orgId.equals(target.getOrganizationId())) {
            // 404 — don't reveal that the employee exists in another company
            throw new ResourceNotFoundException("Employee not found: " + empId);
        }
    }
}
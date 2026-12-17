package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.EmployeeDocumentRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.EmployeeDocument;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.security.CurrentUserOrg;
import com.hrstack.hr_stack.service.EmployeeDocumentService;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

import com.hrstack.hr_stack.dto.EmployeeDocumentUploadResponse;

@RestController
@RequestMapping("/employee/{uuid}/documents")
@Tag(name = "Employee Documents")
@CrossOrigin(origins = "http://localhost:5173")
public class EmployeeDocumentController {

    @Autowired private EmployeeDocumentService employeeDocumentService;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private CurrentUserOrg currentUserOrg;

    // generate upload url (EMPLOYEE only)
    @PreAuthorize("hasRole('EMPLOYEE')")
    @Hidden
    @GetMapping("/upload-url")
    public ResponseEntity<EmployeeDocumentUploadResponse> generateUploadUrl(
            @PathVariable UUID uuid, @RequestParam String documentType) {

        if (!documentType.equalsIgnoreCase("ID_PROOF")
                && !documentType.equalsIgnoreCase("ADDRESS_PROOF")) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(
                employeeDocumentService.generateDocumentUploadUrl(uuid, documentType));
    }

    // save doc details (EMPLOYEE only)
    @PreAuthorize("hasRole('EMPLOYEE')")
    @Hidden
    @PostMapping
    public ResponseEntity<EmployeeDocument> saveDocuments(
            @PathVariable UUID uuid, @RequestBody EmployeeDocumentRequest request) {

        return ResponseEntity.ok(
                employeeDocumentService.saveDocuments(
                        uuid,
                        request.getIdProofType(),
                        request.getIdProofNumber(),
                        request.getIdProofObjectKey(),
                        request.getAddressProofType(),
                        request.getAddressProofNumber(),
                        request.getAddressProofObjectKey()));
    }

    // view-url — ADMIN or employee (self only)
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE')")
    @Hidden
    @GetMapping("/view-url")
    public ResponseEntity<String> getDocumentViewUrl(
            @PathVariable UUID uuid,
            @RequestParam String documentType,
            Authentication authentication) {

        boolean isEmployee = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_EMPLOYEE"));

        if (isEmployee) {
            Employee employee = employeeDocumentService.getEmployeeById(uuid);
            if (!employee.getEmail().equalsIgnoreCase(authentication.getName())) {
                return ResponseEntity.status(403).build();
            }
        } else {
            // TASK 080: admin path — the target employee must belong to the admin's org
            UUID orgId = currentUserOrg.requireOrgId();
            Employee target = employeeRepository.findById(uuid)
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
            if (!orgId.equals(target.getOrganizationId())) {
                // 404 — do not reveal that the employee exists in another company
                throw new ResourceNotFoundException("Employee not found");
            }
        }

        String url = employeeDocumentService.getDocumentViewUrl(uuid, documentType);
        return ResponseEntity.ok(url);
    }
}
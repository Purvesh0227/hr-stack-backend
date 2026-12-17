package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.SalaryStructure;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.SalaryStructureRepository;
import com.hrstack.hr_stack.security.CurrentUserOrg;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class SalaryStructureService {

    private final SalaryStructureRepository salaryStructureRepository;
    private final EmployeeRepository employeeRepository;
    private final CurrentUserOrg currentUserOrg;

    public SalaryStructureService(SalaryStructureRepository salaryStructureRepository,
                                  EmployeeRepository employeeRepository,
                                  CurrentUserOrg currentUserOrg) {
        this.salaryStructureRepository = salaryStructureRepository;
        this.employeeRepository = employeeRepository;
        this.currentUserOrg = currentUserOrg;
    }

    public SalaryStructure createOrUpdateSalaryStructure(SalaryStructure salaryStructure) {

        UUID orgId = currentUserOrg.requireOrgId();

        // TASK 080: the target employee must belong to the admin's org
        Employee employee = employeeRepository.findByEmpId(salaryStructure.getEmpId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee not found: " + salaryStructure.getEmpId()));

        if (!orgId.equals(employee.getOrganizationId())) {
            // 404 — don't reveal the employee exists in another company
            throw new ResourceNotFoundException(
                    "Employee not found: " + salaryStructure.getEmpId());
        }

        Optional<SalaryStructure> existing =
                salaryStructureRepository.findByEmpIdAndOrganizationId(
                        salaryStructure.getEmpId(), orgId);

        if (existing.isPresent()) {
            SalaryStructure existingStructure = existing.get();
            existingStructure.setBasic(salaryStructure.getBasic());
            existingStructure.setHra(salaryStructure.getHra());
            existingStructure.setAllowances(salaryStructure.getAllowances());
            existingStructure.setPfApplicable(salaryStructure.getPfApplicable());
            return salaryStructureRepository.save(existingStructure);
        }

        salaryStructure.setOrganizationId(orgId);
        return salaryStructureRepository.save(salaryStructure);
    }

    public SalaryStructure getSalaryStructure(String empId) {

        UUID orgId = currentUserOrg.requireOrgId();

        //employee must belong to the admin's org
        Employee employee = employeeRepository.findByEmpId(empId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee not found: " + empId));

        if (!orgId.equals(employee.getOrganizationId())) {
            throw new ResourceNotFoundException("Employee not found: " + empId);
        }

        return salaryStructureRepository
                .findByEmpIdAndOrganizationId(empId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Salary structure not found for employee: " + empId));
    }
}
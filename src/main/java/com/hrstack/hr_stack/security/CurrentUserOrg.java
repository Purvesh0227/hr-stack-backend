package com.hrstack.hr_stack.security;

import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Resolves the logged-in user's organizationId from the SecurityContext. */
@Component
public class CurrentUserOrg {

    private final EmployeeRepository employeeRepository;

    public CurrentUserOrg(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    public UUID requireOrgId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Employee user = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException("User not found"));
        if (user.getOrganizationId() == null) {
            throw new BadRequestException("No organization linked to this account");
        }
        return user.getOrganizationId();
    }
}
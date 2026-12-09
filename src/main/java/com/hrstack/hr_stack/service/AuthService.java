package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.LoginResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.security.JwtService;
import org.springframework.stereotype.Service;
import com.hrstack.hr_stack.repository.OrganizationRepository;

@Service
public class AuthService {

    private final JwtService jwtService;
    private final OrganizationRepository organizationRepository;

    public AuthService(JwtService jwtService, OrganizationRepository organizationRepository) {
        this.jwtService = jwtService;
        this.organizationRepository = organizationRepository;
    }

    public LoginResponse issueLogin(Employee employee) {
        String token = jwtService.generateToken(employee.getEmail(), employee.getRole());
        LoginResponse response = new LoginResponse(token, employee);

        if (employee.getOrganizationId() != null) {
            organizationRepository.findById(employee.getOrganizationId())
                    .ifPresent(org -> {
                        response.setOrganizationName(org.getName());
                        response.setOrganizationStatus(org.getStatus());
                    });
        }
        return response;
    }
}
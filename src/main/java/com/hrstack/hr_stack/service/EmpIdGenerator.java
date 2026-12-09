package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.UUID;

@Service
public class EmpIdGenerator {

    private final OrganizationRepository organizationRepository;

    public EmpIdGenerator(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }


    @Transactional(propagation = Propagation.MANDATORY)
    public String next(UUID organizationId) {

        if (organizationRepository.incrementEmpSeq(organizationId) == 0) {
            throw new ResourceNotFoundException("Organization not found");
        }

        int seq = organizationRepository.findLastEmpSeq(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        String code = organizationRepository.findOrgCodeById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        return String.format("%s_%d_%03d", code, Year.now().getValue(), seq);
    }
}
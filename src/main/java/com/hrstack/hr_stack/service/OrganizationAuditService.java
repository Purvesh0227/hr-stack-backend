package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.entity.OrganizationAuditLog;
import com.hrstack.hr_stack.repository.OrganizationAuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrganizationAuditService {

    private final OrganizationAuditLogRepository repository;

    public OrganizationAuditService(OrganizationAuditLogRepository repository) {
        this.repository = repository;
    }

    // Joins the caller's transaction, so the action and its history are saved together
    @Transactional
    public void log(UUID organizationId, UUID actorId, String action, String details) {
        OrganizationAuditLog entry = new OrganizationAuditLog();
        entry.setOrganizationId(organizationId);
        entry.setActorId(actorId);
        entry.setAction(action);
        entry.setDetails(details);
        entry.setCreatedOn(System.currentTimeMillis());
        repository.save(entry);
    }
}
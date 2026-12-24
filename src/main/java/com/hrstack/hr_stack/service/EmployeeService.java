package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.EmployeeProfileResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.EmployeeDocument;
import com.hrstack.hr_stack.enums.EmployeeStatus;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeDocumentRepository;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.security.CurrentUserOrg;
import com.hrstack.hr_stack.security.Roles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Year;
import java.util.List;
import java.util.UUID;

import static org.apache.commons.io.FilenameUtils.getExtension;

@Service
public class EmployeeService {

    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private EmployeeDocumentRepository employeeDocumentRepository;
    @Autowired private MinioStorageService minioStorageService;
    @Autowired private InAppNotificationService inAppNotificationService;
    @Autowired private NotificationService notificationService;
    @Autowired private EmailVerificationService emailVerificationService;
    @Autowired private CurrentUserOrg currentUserOrg;

    @Value("${s3.temp-bucket}")      private String tempBucket;
    @Value("${s3.permanent-bucket}") private String permanentBucket;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 50;

    // =========================================================
    // TASK 080: org-scoping helper for admin-path lookups
    // =========================================================

    private Employee requireOwnedEmployee(UUID id) {
        UUID orgId = currentUserOrg.requireOrgId();
        Employee target = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        if (!orgId.equals(target.getOrganizationId())) {
            throw new ResourceNotFoundException("Employee not found");
        }
        return target;
    }

    private Employee requireOwnedEmployeeByEmail(String email) {
        UUID orgId = currentUserOrg.requireOrgId();
        Employee target = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        if (!orgId.equals(target.getOrganizationId())) {
            throw new ResourceNotFoundException("Employee not found");
        }
        return target;
    }

    // =========================================================
    // PROFILE PHOTO VALIDATION
    // =========================================================

    private void validateProfilePhoto(MultipartFile file) {
        long maxSize = 2 * 1024 * 1024;
        if (file.getSize() > maxSize) {
            throw new BadRequestException("Profile photo must not exceed 2 MB.");
        }
        String contentType = file.getContentType();
        if (contentType == null
                || (!contentType.equals("image/jpeg")
                && !contentType.equals("image/png"))) {
            throw new BadRequestException("Only JPG, JPEG and PNG profile photos are allowed.");
        }
    }

    private String getExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) return ".jpg";
        return fileName.substring(fileName.lastIndexOf(".")).toLowerCase();
    }

    // =========================================================
    // LOGIN
    // =========================================================

    public Employee login(String email, String password) {
        Employee employee = employeeRepository
                .findByEmailIgnoreCase(email == null ? "" : email.trim())
                .orElseThrow(() -> new BadRequestException("Invalid email or password"));

        if (!encoder.matches(password, employee.getPassword())) {
            throw new BadRequestException("Invalid email or password");
        }
        return employee;
    }

    // =========================================================
    // GET ALL EMPLOYEES / ADMINS
    // =========================================================

    public PageResponse<Employee> getAllEmployees(
            String search, String status, Long from, Long to,
            int page, int size) {

        String statusFilter = normalizeStatus(status);
        long fromMillis = from == null ? 0L : Math.max(from, 0L);
        long toMillis = to == null ? Long.MAX_VALUE : to;
        validateDateRange(fromMillis, toMillis);

        return searchByRole("EMPLOYEE", search, statusFilter,
                fromMillis, toMillis, page, size);
    }

    private PageResponse<Employee> searchByRole(
            String role, String search, String statusFilter,
            long fromMillis, long toMillis, int page, int size) {

        String currentEmail = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication().getName();
        Employee currentUser = employeeRepository.findByEmail(currentEmail)
                .orElseThrow(() -> new BadRequestException("User not found"));

        UUID orgId = currentUser.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException("No organization linked to this account");
        }

        String term = search == null ? "" : search.trim();
        if (term.length() > MAX_SEARCH_LENGTH) {
            term = term.substring(0, MAX_SEARCH_LENGTH);
        }

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.ASC, "empId"));

        return PageResponse.from(
                employeeRepository.searchByRole(
                        orgId, role, statusFilter, fromMillis, toMillis,
                        toLikePattern(term), pageable));
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) return "";
        try {
            return EmployeeStatus.valueOf(status.trim().toUpperCase()).name();
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid status filter.");
        }
    }

    private void validateDateRange(long fromMillis, long toMillis) {
        if (fromMillis > toMillis) {
            throw new BadRequestException("Start date cannot be after end date.");
        }
    }

    private String toLikePattern(String term) {
        String escaped = term.toLowerCase()
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    public PageResponse<Employee> getAllAdmins(
            String search, Long from, Long to, int page, int size) {
        long fromMillis = from == null ? 0L : Math.max(from, 0L);
        long toMillis = to == null ? Long.MAX_VALUE : to;
        validateDateRange(fromMillis, toMillis);
        return searchByRole("ADMIN", search, "",
                fromMillis, toMillis, page, size);
    }

    // =========================================================
    // GET ADMIN PROFILE — org-scoped
    // =========================================================

    public EmployeeProfileResponse getAdminProfile(String email) {
        Employee employee = requireOwnedEmployeeByEmail(email);

        if (!"ADMIN".equalsIgnoreCase(employee.getRole())) {
            throw new AccessDeniedException("Access denied. You are not Admin");
        }

        String profilePhotoUrl = null;
        if (employee.getProfilePhotoObjectKey() != null
                && !employee.getProfilePhotoObjectKey().isBlank()) {
            profilePhotoUrl = minioStorageService.getSignedUrl(
                    permanentBucket, employee.getProfilePhotoObjectKey());
        }

        return new EmployeeProfileResponse(
                employee.getId().toString(), employee.getEmpId(),
                employee.getFirstName(), employee.getLastName(),
                employee.getEmail(), employee.getMobile(),
                employee.getRole(), employee.getStatus(),
                profilePhotoUrl, employee.getCreatedOn(),
                employee.getUpdatedOn(), null,
                employee.getAddress(), employee.getEmergencyContactName(),
                employee.getEmergencyContactPhone(), employee.getPanNumber(),
                employee.getBankAccountNumber(), employee.getBankIfscCode(),
                employee.getBankName());
    }

    // =========================================================
    // FIND EMPLOYEE BY EMAIL — org-scoped
    // =========================================================

    public Employee getEmployeeByEmail(String email) {
        return requireOwnedEmployeeByEmail(email);
    }

    // =========================================================
    // GET EMPLOYEE PROFILE BY UUID — org-scoped
    // =========================================================

    public EmployeeProfileResponse getEmployeeById(UUID id) {
        Employee employee = requireOwnedEmployee(id);

        String profilePhotoUrl = null;
        if (employee.getProfilePhotoObjectKey() != null
                && !employee.getProfilePhotoObjectKey().isBlank()) {
            profilePhotoUrl = minioStorageService.getSignedUrl(
                    permanentBucket, employee.getProfilePhotoObjectKey());
        }

        EmployeeDocument documents = employeeDocumentRepository
                .findByEmployeeId(id)
                .orElse(null);

        return new EmployeeProfileResponse(
                employee.getId().toString(), employee.getEmpId(),
                employee.getFirstName(), employee.getLastName(),
                employee.getEmail(), employee.getMobile(),
                employee.getRole(), employee.getStatus(),
                profilePhotoUrl, employee.getCreatedOn(),
                employee.getUpdatedOn(), documents,
                employee.getAddress(), employee.getEmergencyContactName(),
                employee.getEmergencyContactPhone(), employee.getPanNumber(),
                employee.getBankAccountNumber(), employee.getBankIfscCode(),
                employee.getBankName());
    }

    // =========================================================
    // UPDATE EMPLOYEE DETAILS — org-scoped
    // =========================================================

    public Employee updateEmployee(UUID id, Employee updatedEmployee) {
        Employee existingEmployee = requireOwnedEmployee(id);

        existingEmployee.setFirstName(updatedEmployee.getFirstName());
        existingEmployee.setLastName(updatedEmployee.getLastName());
        existingEmployee.setMobile(updatedEmployee.getMobile());
        existingEmployee.setUpdatedOn(System.currentTimeMillis());

        return employeeRepository.save(existingEmployee);
    }

    // =========================================================
    // DELETE EMPLOYEE — org-scoped
    // =========================================================

    public void deleteEmployee(UUID id) {
        Employee target = requireOwnedEmployee(id);
        employeeRepository.delete(target);
    }

    // =========================================================
    // GENERATE EMPLOYEE ID — legacy
    // =========================================================

    public String generateEmpId() {
        int currentYear = Year.now().getValue();
        String prefix = "HRStack_" + currentYear + "_IT_";

        List<Employee> employees = employeeRepository.findAll();
        int maxSequence = 0;
        for (Employee employee : employees) {
            if (employee.getEmpId() != null && employee.getEmpId().startsWith(prefix)) {
                String sequencePart = employee.getEmpId().substring(prefix.length());
                try {
                    int sequence = Integer.parseInt(sequencePart);
                    if (sequence > maxSequence) maxSequence = sequence;
                } catch (NumberFormatException ignored) { }
            }
        }
        return prefix + String.format("%03d", maxSequence + 1);
    }

    // =========================================================
    // REQUEST EMPLOYEE DOCUMENTS — org-scoped
    // =========================================================

    public Employee requestDocuments(UUID id) {
        Employee employee = requireOwnedEmployee(id);

        employee.setStatus(EmployeeStatus.PENDING_VERIFICATION.name());
        employee.setUpdatedOn(System.currentTimeMillis());

        Employee savedEmployee = employeeRepository.save(employee);

        notificationService.sendDocumentVerificationRequest(savedEmployee);

        inAppNotificationService.createNotification(
                savedEmployee.getId(),
                "DOCUMENT_REQUEST",
                "Please upload the required documents for verification.");

        return savedEmployee;
    }

    // =========================================================
    // ACTIVATE EMPLOYEE — org-scoped
    // =========================================================

    public Employee activateEmployee(UUID id) {
        Employee employee = requireOwnedEmployee(id);

        if (!EmployeeStatus.PENDING_VERIFICATION.name()
                .equalsIgnoreCase(employee.getStatus())) {
            throw new BadRequestException("Employee is not pending document verification");
        }

        EmployeeDocument documents = employeeDocumentRepository
                .findByEmployeeId(id)
                .orElseThrow(() -> new BadRequestException("Employee documents not submitted"));

        if (documents.getIdProofType() == null
                || documents.getIdProofNumber() == null
                || documents.getIdProofObjectKey() == null) {
            throw new BadRequestException("ID proof is incomplete");
        }
        if (documents.getAddressProofType() == null
                || documents.getAddressProofNumber() == null
                || documents.getAddressProofObjectKey() == null) {
            throw new BadRequestException("Address proof is incomplete");
        }
        if (!minioStorageService.exists(tempBucket, documents.getIdProofObjectKey())) {
            throw new BadRequestException("ID proof file not found in temporary storage");
        }
        if (!minioStorageService.exists(tempBucket, documents.getAddressProofObjectKey())) {
            throw new BadRequestException("Address proof file not found in temporary storage");
        }

        minioStorageService.move(tempBucket,
                documents.getIdProofObjectKey(), permanentBucket,
                documents.getIdProofObjectKey());
        minioStorageService.move(tempBucket,
                documents.getAddressProofObjectKey(), permanentBucket,
                documents.getAddressProofObjectKey());

        employee.setStatus(EmployeeStatus.ACTIVE.name());

        Employee savedEmployee = employeeRepository.save(employee);

        inAppNotificationService.createNotification(
                savedEmployee.getId(),
                "DOCUMENTS_VERIFIED",
                "Your documents have been verified successfully.");
        inAppNotificationService.createNotification(
                savedEmployee.getId(),
                "ACCOUNT_ACTIVATED",
                "Your account has been activated successfully.");

        return savedEmployee;
    }

    // =========================================================
    // UPDATE EMPLOYEE PROFILE PHOTO — org-scoped
    // =========================================================

    public Employee updateEmployeeProfilePhoto(UUID id, MultipartFile profilePhoto) {
        Employee existingEmployee = requireOwnedEmployee(id);

        if (profilePhoto == null || profilePhoto.isEmpty()) {
            throw new BadRequestException("Profile photo is required");
        }

        validateProfilePhoto(profilePhoto);

        try {
            String extension = getExtension(profilePhoto.getOriginalFilename());
            String objectKey = "employee-profile/" + existingEmployee.getEmpId()
                    + "/profile-picture" + extension;

            minioStorageService.upload(
                    permanentBucket,
                    objectKey,
                    profilePhoto.getBytes(),
                    profilePhoto.getContentType());

            existingEmployee.setProfilePhotoObjectKey(objectKey);
            existingEmployee.setUpdatedOn(System.currentTimeMillis());
            return employeeRepository.save(existingEmployee);
        } catch (Exception e) {
            throw new RuntimeException("Failed to update profile photo", e);
        }
    }

    // =========================================================
    // TWO-FACTOR PREFERENCE
    // =========================================================

    public boolean getTwoFactorPreference(String email) {
        return getEmployeeByEmail(email).isTwoFactorEnabled();
    }

    public boolean updateTwoFactorPreference(String email, boolean enabled) {
        Employee employee = getEmployeeByEmail(email);
        if (!enabled && Roles.isSystemAdmin(employee.getRole())) {
            throw new BadRequestException(
                    "Two-factor authentication cannot be turned off for system admin.");
        }
        employee.setTwoFactorEnabled(enabled);
        return employeeRepository.save(employee).isTwoFactorEnabled();
    }
}
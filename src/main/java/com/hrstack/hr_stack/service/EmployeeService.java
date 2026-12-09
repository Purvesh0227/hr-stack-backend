package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.EmployeeProfileResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.dto.RegisterEmployeeRequest;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.EmployeeDocument;
import com.hrstack.hr_stack.enums.EmployeeStatus;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeDocumentRepository;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;


import java.time.Year;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import static org.apache.commons.io.FilenameUtils.getExtension;
import com.hrstack.hr_stack.security.Roles;

@Service
public class EmployeeService {

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private EmployeeDocumentRepository employeeDocumentRepository;

    @Autowired
    private MinioStorageService minioStorageService;

    @Autowired
    private InAppNotificationService inAppNotificationService;

    @Value("${s3.temp-bucket}")
    private String tempBucket;

    @Value("${s3.permanent-bucket}")
    private String permanentBucket;

    private final BCryptPasswordEncoder encoder =
            new BCryptPasswordEncoder();

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private EmailVerificationService emailVerificationService;


    // =========================================================
    // REGISTER EMPLOYEE
    // =========================================================

    public Employee registerEmployee(RegisterEmployeeRequest request) {
        if (employeeRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new BadRequestException(
                    "Email already exists. Please use another email."
            );
        }

        // Email must be verified
        emailVerificationService.assertVerified(request.getEmail());


        Employee employee = new Employee();
        employee.setFirstName(request.getFirstName());
        employee.setLastName(request.getLastName());
        employee.setEmail(request.getEmail());
        employee.setMobile(request.getMobile());
        employee.setEmpId(generateEmpId());
        employee.setRole("EMPLOYEE");
        employee.setPassword(encoder.encode(request.getPassword()));
        employee.setTwoFactorEnabled(request.isTwoFactorEnabled());

        if (request.getProfilePhoto() != null
                && !request.getProfilePhoto().isEmpty()) {
            MultipartFile profilePhoto = request.getProfilePhoto();
            validateProfilePhoto(profilePhoto);

            try {
                String objectKey =
                        "employee-profile/"
                                + employee.getEmpId()
                                + "/profile-picture"
                                + getExtension(profilePhoto.getOriginalFilename());

                minioStorageService.upload(
                        permanentBucket,
                        objectKey,
                        profilePhoto.getBytes(),
                        profilePhoto.getContentType()
                );

                employee.setProfilePhotoObjectKey(objectKey);
            } catch (Exception e) {
                throw new RuntimeException(
                        "Failed to upload profile photo",
                        e
                );
            }
        }

        long currentTime = System.currentTimeMillis();
        employee.setCreatedOn(currentTime);
        employee.setUpdatedOn(currentTime);

        Employee savedEmployee = employeeRepository.save(employee);

        emailVerificationService.consume(request.getEmail());

        List<Employee> admins =
                employeeRepository.findByRoleIgnoreCase("ADMIN");

        for (Employee admin : admins) {
            inAppNotificationService.createNotification(
                    admin.getId(),
                    "NEW_EMPLOYEE_REGISTERED",
                    "A new employee has registered. Action required."
            );
        }

        return savedEmployee;
    }


    // =========================================================
    // PROFILE PHOTO VALIDATION
    // =========================================================

    private void validateProfilePhoto(MultipartFile file) {

        long maxSize = 2 * 1024 * 1024;

        if (file.getSize() > maxSize) {

            throw new BadRequestException(
                    "Profile photo must not exceed 2 MB."
            );
        }

        String contentType = file.getContentType();

        if (contentType == null
                || (!contentType.equals("image/jpeg")
                && !contentType.equals("image/png"))) {

            throw new BadRequestException(
                    "Only JPG, JPEG and PNG profile photos are allowed."
            );
        }
    }


    // =========================================================
    // GET FILE EXTENSION
    // =========================================================

    private String getExtension(String fileName) {

        if (fileName == null || !fileName.contains(".")) {

            return ".jpg";
        }

        return fileName
                .substring(fileName.lastIndexOf("."))
                .toLowerCase();
    }


    // =========================================================
    // CREATE ADMIN
    // =========================================================

    public Employee createAdmin(Employee employee) {

        if (employeeRepository.existsByEmailIgnoreCase(
                employee.getEmail())) {

            throw new BadRequestException(
                    "Email already exists. Please use another email."
            );
        }

        employee.setEmpId(generateEmpId());

        employee.setPassword(
                encoder.encode(employee.getPassword())
        );

        employee.setRole("ADMIN");


        long currentTime = System.currentTimeMillis();
        employee.setCreatedOn(currentTime);
        employee.setUpdatedOn(currentTime);

        return employeeRepository.save(employee);
    }


    // =========================================================
    // LOGIN
    // =========================================================

    public Employee login(
            String email,
            String password) {

        Employee employee = employeeRepository
                .findByEmailIgnoreCase(email == null ? "" : email.trim())
                .orElseThrow(() -> new BadRequestException("Invalid email or password"));

        if (!encoder.matches(password, employee.getPassword())) {
            throw new BadRequestException("Invalid email or password");
        }

        return employee;
    }


    // =========================================================
    // GET ALL EMPLOYEES
    // =========================================================

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 50;

    public PageResponse<Employee> getAllEmployees(
            String search, String status, Long from, Long to,
            int page, int size) {

        // Validate input first, so bad input never reaches the database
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

        // 1. Get current logged-in user
        String currentEmail = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication().getName();

        Employee currentUser = employeeRepository.findByEmail(currentEmail)
                .orElseThrow(() -> new BadRequestException("User not found"));

        // 2. Get their org ID
        UUID orgId = currentUser.getOrganizationId();

        if (orgId == null) {
            throw new BadRequestException("No organization linked to this account");
        }

        String term = search == null ? "" : search.trim();
        if (term.length() > MAX_SEARCH_LENGTH) {
            term = term.substring(0, MAX_SEARCH_LENGTH);
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Pageable pageable = PageRequest.of(
                safePage, safeSize, Sort.by(Sort.Direction.ASC, "empId"));

        // 3. Pass orgId to the repository
        return PageResponse.from(
                employeeRepository.searchByRole(
                        orgId, role, statusFilter, fromMillis, toMillis,
                        toLikePattern(term), pageable));
    }

    // Validates and normalizes the status filter. "" means no filter.
    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "";
        }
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

    // Escapes % and _ so a user typing them can't change the search meaning
    private String toLikePattern(String term) {
        String escaped = term.toLowerCase()
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }


    // =========================================================
    // GET ALL ADMINS
    // =========================================================

    public PageResponse<Employee> getAllAdmins(
            String search, Long from, Long to, int page, int size) {

        long fromMillis = from == null ? 0L : Math.max(from, 0L);
        long toMillis = to == null ? Long.MAX_VALUE : to;
        validateDateRange(fromMillis, toMillis);

        return searchByRole("ADMIN", search, "",
                fromMillis, toMillis, page, size);
    }


    // =========================================================
    // GET ADMIN PROFILE
    // =========================================================

    public EmployeeProfileResponse getAdminProfile(
            String email) {

        Employee employee =
                employeeRepository
                        .findByEmail(email)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Admin not found"
                                )
                        );

        if (!"ADMIN".equalsIgnoreCase(
                employee.getRole())) {

            throw new AccessDeniedException(
                    "Access denied. You are not Admin"
            );
        }

        String profilePhotoUrl = null;

        if (employee.getProfilePhotoObjectKey() != null
                && !employee.getProfilePhotoObjectKey().isBlank()) {

            profilePhotoUrl =
                    minioStorageService.getSignedUrl(
                            permanentBucket,
                            employee.getProfilePhotoObjectKey()
                    );
        }

        return new EmployeeProfileResponse(
                employee.getId().toString(),
                employee.getEmpId(),
                employee.getFirstName(),
                employee.getLastName(),
                employee.getEmail(),
                employee.getMobile(),
                employee.getRole(),
                employee.getStatus(),
                profilePhotoUrl,
                employee.getCreatedOn(),
                employee.getUpdatedOn(),
                null
        );
    }


    // =========================================================
    // FIND EMPLOYEE BY EMAIL
    // =========================================================

    public Employee getEmployeeByEmail(
            String email) {

        return employeeRepository
                .findByEmail(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Employee not found with email: "
                                        + email
                        )
                );
    }


    // =========================================================
    // GET EMPLOYEE PROFILE BY UUID
    // =========================================================

    public EmployeeProfileResponse getEmployeeById(
            UUID id) {

        Employee employee =
                employeeRepository
                        .findById(id)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Employee not found with id: "
                                                + id
                                )
                        );

        String profilePhotoUrl = null;

        if (employee.getProfilePhotoObjectKey() != null
                && !employee.getProfilePhotoObjectKey().isBlank()) {

            profilePhotoUrl =
                    minioStorageService.getSignedUrl(
                            permanentBucket,
                            employee.getProfilePhotoObjectKey()
                    );
        }

        // Fetch uploaded employee documents
        EmployeeDocument documents =
                employeeDocumentRepository
                        .findByEmployeeId(id)
                        .orElse(null);

        return new EmployeeProfileResponse(
                employee.getId().toString(),
                employee.getEmpId(),
                employee.getFirstName(),
                employee.getLastName(),
                employee.getEmail(),
                employee.getMobile(),
                employee.getRole(),
                employee.getStatus(),
                profilePhotoUrl,
                employee.getCreatedOn(),
                employee.getUpdatedOn(),
                documents
        );
    }

    // =========================================================
    // UPDATE EMPLOYEE DETAILS
    // =========================================================

    public Employee updateEmployee(
            UUID id,
            Employee updatedEmployee) {

        Employee existingEmployee =
                employeeRepository
                        .findById(id)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Employee not found"
                                )
                        );

        existingEmployee.setFirstName(updatedEmployee.getFirstName());

        existingEmployee.setLastName(updatedEmployee.getLastName());

        existingEmployee.setMobile(updatedEmployee.getMobile());

        existingEmployee.setUpdatedOn(System.currentTimeMillis());

        return employeeRepository.save(existingEmployee);
    }

    // =========================================================
    // DELETE EMPLOYEE
    // =========================================================

    public void deleteEmployee(UUID id) {

        if (!employeeRepository.existsById(id)) {

            throw new ResourceNotFoundException(
                    "Employee not found"
            );
        }

        employeeRepository.deleteById(id);
    }


    // =========================================================
    // GENERATE EMPLOYEE ID
    // =========================================================

    public String generateEmpId() {

        int currentYear =
                Year.now().getValue();

        String prefix =
                "HRStack_" + currentYear + "_IT_";

        List<Employee> employees =
                employeeRepository.findAll();

        int maxSequence = 0;

        for (Employee employee : employees) {

            if (employee.getEmpId() != null
                    && employee.getEmpId()
                    .startsWith(prefix)) {

                String sequencePart =
                        employee.getEmpId()
                                .substring(prefix.length());

                try {

                    int sequence =
                            Integer.parseInt(sequencePart);

                    if (sequence > maxSequence) {
                        maxSequence = sequence;
                    }

                } catch (NumberFormatException ignored) {
                    // Ignore invalid employee ID values
                }
            }
        }

        int nextSequence =
                maxSequence + 1;

        return prefix +
                String.format(
                        "%03d",
                        nextSequence
                );
    }


    // =========================================================
    // REQUEST EMPLOYEE DOCUMENTS
    // =========================================================

    public Employee requestDocuments(UUID id) {

        Employee employee =
                employeeRepository
                        .findById(id)
                        .orElseThrow(() ->
                                new ResourceNotFoundException("Employee not found with id: " + id)
                        );

        employee.setStatus(EmployeeStatus.PENDING_VERIFICATION.name());

        employee.setUpdatedOn(System.currentTimeMillis());

        Employee savedEmployee =
                employeeRepository.save(employee);

        notificationService
                .sendDocumentVerificationRequest(
                        savedEmployee
                );

        inAppNotificationService.createNotification(
                savedEmployee.getId(),
                "DOCUMENT_REQUEST",
                "Please upload the required documents for verification."
        );

        return savedEmployee;
    }


    // =========================================================
    // ACTIVATE EMPLOYEE AFTER DOCUMENT VERIFICATION
    // =========================================================

    public Employee activateEmployee(UUID id) {

        Employee employee =
                employeeRepository
                        .findById(id)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Employee not found"
                                )
                        );

        if (!EmployeeStatus.PENDING_VERIFICATION.name()
                .equalsIgnoreCase(employee.getStatus())) {

            throw new BadRequestException(
                    "Employee is not pending document verification"
            );
        }

        EmployeeDocument documents =
                employeeDocumentRepository
                        .findByEmployeeId(id)
                        .orElseThrow(() ->
                                new BadRequestException(
                                        "Employee documents not submitted"
                                )
                        );

        if (documents.getIdProofType() == null
                || documents.getIdProofNumber() == null
                || documents.getIdProofObjectKey() == null) {

            throw new BadRequestException(
                    "ID proof is incomplete"
            );
        }

        if (documents.getAddressProofType() == null
                || documents.getAddressProofNumber() == null
                || documents.getAddressProofObjectKey() == null) {

            throw new BadRequestException(
                    "Address proof is incomplete"
            );
        }

        // Verify ID proof exists in TEMP bucket
        if (!minioStorageService.exists(
                tempBucket,
                documents.getIdProofObjectKey())) {

            throw new BadRequestException(
                    "ID proof file not found in temporary storage"
            );
        }

        // Verify address proof exists in TEMP bucket
        if (!minioStorageService.exists(
                tempBucket,
                documents.getAddressProofObjectKey())) {

            throw new BadRequestException(
                    "Address proof file not found in temporary storage"
            );
        }

        // Move ID proof to permanent bucket
        minioStorageService.move(
                tempBucket,
                documents.getIdProofObjectKey(),
                permanentBucket,
                documents.getIdProofObjectKey()
        );

        // Move address proof to permanent bucket
        minioStorageService.move(
                tempBucket,
                documents.getAddressProofObjectKey(),
                permanentBucket,
                documents.getAddressProofObjectKey()
        );

        employee.setStatus(EmployeeStatus.ACTIVE.name());

        Employee savedEmployee = employeeRepository.save(employee);

        inAppNotificationService.createNotification(
                savedEmployee.getId(),
                "DOCUMENTS_VERIFIED",
                "Your documents have been verified successfully."
        );
        inAppNotificationService.createNotification(
                savedEmployee.getId(),
                "ACCOUNT_ACTIVATED",
                "Your account has been activated successfully."
        );

        return savedEmployee;
    }


    // =========================================================
    // UPDATE EMPLOYEE PROFILE PHOTO
    // =========================================================

    public Employee updateEmployeeProfilePhoto(
            UUID id,
            MultipartFile profilePhoto) {

        Employee existingEmployee =
                employeeRepository
                        .findById(id)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Employee not found"
                                )
                        );

        if (profilePhoto == null
                || profilePhoto.isEmpty()) {

            throw new BadRequestException(
                    "Profile photo is required"
            );
        }

        // Validate profile photo
        validateProfilePhoto(profilePhoto);

        try {

            String extension =
                    getExtension(
                            profilePhoto.getOriginalFilename()
                    );

            String objectKey =
                    "employee-profile/"
                            + existingEmployee.getEmpId()
                            + "/profile-picture"
                            + extension;

            minioStorageService.upload(
                    permanentBucket,
                    objectKey,
                    profilePhoto.getBytes(),
                    profilePhoto.getContentType()
            );

            // Update object key in database
            existingEmployee.setProfilePhotoObjectKey(
                    objectKey
            );

            existingEmployee.setUpdatedOn(
                    System.currentTimeMillis()
            );

            return employeeRepository.save(
                    existingEmployee
            );

        } catch (Exception e) {

            throw new RuntimeException(
                    "Failed to update profile photo",
                    e
            );
        }
    }

//    register employee using google sign up


    public Employee registerGoogleEmployee(String email,
                                           String googleSub,
                                           String firstName,
                                           String lastName,
                                           String mobile,
                                           String password,
                                           boolean twoFactorEnabled) {

        if (employeeRepository.existsByEmailIgnoreCase(email)
                || employeeRepository.findByGoogleSub(googleSub).isPresent()) {
            throw new BadRequestException(
                    "Account already exists. Please sign in.");
        }

        if (employeeRepository.existsByMobile(mobile)) {
            throw new BadRequestException(
                    "Mobile number already exists. Please use another number.");
        }

        long now = System.currentTimeMillis();

        Employee employee = new Employee();
        employee.setFirstName(firstName);
        employee.setLastName(lastName);
        employee.setEmail(email);
        employee.setMobile(mobile);
        employee.setEmpId(generateEmpId());
        employee.setRole("EMPLOYEE");
        employee.setPassword(encoder.encode(password));
        employee.setTwoFactorEnabled(twoFactorEnabled);
        employee.setGoogleSub(googleSub);
        employee.setGoogleLinkedOn(now);
        employee.setCreatedOn(now);
        employee.setUpdatedOn(now);

        Employee saved = employeeRepository.save(employee);

        // same admin alert as normal registration
        List<Employee> admins = employeeRepository.findByRoleIgnoreCase("ADMIN");
        for (Employee admin : admins) {
            inAppNotificationService.createNotification(
                    admin.getId(),
                    "NEW_EMPLOYEE_REGISTERED",
                    "A new employee has registered. Action required."
            );
        }

        return saved;
    }


    public boolean getTwoFactorPreference(String email) {
        Employee employee = getEmployeeByEmail(email);
        return employee.isTwoFactorEnabled();
    }

    public boolean updateTwoFactorPreference(
            String email,
            boolean enabled
    ) {
        Employee employee = getEmployeeByEmail(email);
        if (!enabled && Roles.isSystemAdmin(employee.getRole())) {
            throw new BadRequestException(
                    "Two-factor authentication cannot be turned off for system admin.");
        }
        employee.setTwoFactorEnabled(enabled);
        Employee savedEmployee = employeeRepository.save(employee);
        return savedEmployee.isTwoFactorEnabled();
    }

}
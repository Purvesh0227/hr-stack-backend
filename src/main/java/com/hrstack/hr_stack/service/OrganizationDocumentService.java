package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.DocumentViewUrlResponse;
import com.hrstack.hr_stack.entity.Organization;
import com.hrstack.hr_stack.entity.OrganizationDocument;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.OrganizationDocumentRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Udyam and Shop Act documents of a company: upload, verify, reject, view. */
@Service
public class OrganizationDocumentService {

    public static final Set<String> DOC_TYPES = Set.of("UDYAM", "SHOP_ACT");

    private static final long MAX_BYTES = 2L * 1024 * 1024;

    private final OrganizationRepository organizationRepository;
    private final OrganizationDocumentRepository documentRepository;
    private final MinioStorageService minioStorageService;
    private final OrganizationAuditService auditService;

    @Value("${s3.permanent-bucket}")
    private String bucket;

    public OrganizationDocumentService(OrganizationRepository organizationRepository,
                                       OrganizationDocumentRepository documentRepository,
                                       MinioStorageService minioStorageService,
                                       OrganizationAuditService auditService) {
        this.organizationRepository = organizationRepository;
        this.documentRepository = documentRepository;
        this.minioStorageService = minioStorageService;
        this.auditService = auditService;
    }

    /** Stores the file, then creates or replaces the document row. Replacing resets status to PENDING. */
    @Transactional
    public void upload(UUID orgId, String docType, String docNumber,
                       MultipartFile file, UUID actorId) {

        requireOrganization(orgId);
        String type = normalizeDocType(docType);
        String number = normalizeDocNumber(docNumber);
        CheckedFile checked = readAndCheck(file);

        String objectKey = "organization-docs/" + orgId + "/"
                + type.toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID()
                + extensionFor(checked.contentType());

        try {
            minioStorageService.upload(bucket, objectKey, checked.bytes(), checked.contentType());
        } catch (Exception e) {
            throw new IllegalStateException("Could not store the document", e);
        }

        OrganizationDocument doc = documentRepository
                .findByOrganizationIdAndDocType(orgId, type)
                .orElseGet(OrganizationDocument::new);

        doc.setOrganizationId(orgId);
        doc.setDocType(type);
        doc.setDocNumber(number);
        doc.setObjectKey(objectKey);
        doc.setContentType(checked.contentType());
        doc.setSizeBytes((long) checked.bytes().length);
        doc.setStatus("PENDING");
        doc.setRemark(null);
        doc.setVerifiedBy(null);
        doc.setVerifiedOn(null);
        doc.setUploadedOn(System.currentTimeMillis());
        documentRepository.save(doc);

        auditService.log(orgId, actorId, "DOC_UPLOADED", type + " uploaded");
    }

    @Transactional
    public void verify(UUID orgId, String docType, UUID actorId) {
        OrganizationDocument doc = requireDocument(orgId, docType);

        doc.setStatus("VERIFIED");
        doc.setRemark(null);
        doc.setVerifiedBy(actorId);
        doc.setVerifiedOn(System.currentTimeMillis());
        documentRepository.save(doc);

        auditService.log(orgId, actorId, "DOC_VERIFIED", doc.getDocType() + " verified");
    }

    @Transactional
    public void reject(UUID orgId, String docType, String remark, UUID actorId) {
        OrganizationDocument doc = requireDocument(orgId, docType);

        doc.setStatus("REJECTED");
        doc.setRemark(remark);
        doc.setVerifiedBy(actorId);
        doc.setVerifiedOn(System.currentTimeMillis());
        documentRepository.save(doc);

        auditService.log(orgId, actorId, "DOC_REJECTED", doc.getDocType() + ": " + remark);
    }

    /** Short-lived link to view the private file. Every view is logged. */
    @Transactional
    public DocumentViewUrlResponse viewUrl(UUID orgId, String docType, UUID actorId) {
        OrganizationDocument doc = requireDocument(orgId, docType);

        String url = minioStorageService.getSignedUrl(bucket, doc.getObjectKey());

        auditService.log(orgId, actorId, "DOC_VIEWED", doc.getDocType() + " viewed");
        return new DocumentViewUrlResponse(url);
    }

    // ---------------- helpers ----------------

    private Organization requireOrganization(UUID orgId) {
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
    }

    private OrganizationDocument requireDocument(UUID orgId, String docType) {
        String type = normalizeDocType(docType);
        return documentRepository.findByOrganizationIdAndDocType(orgId, type)
                .orElseThrow(() -> new ResourceNotFoundException("This document has not been uploaded yet"));
    }

    private String normalizeDocType(String docType) {
        String type = docType == null ? "" : docType.trim().toUpperCase(Locale.ROOT);
        if (!DOC_TYPES.contains(type)) {
            throw new BadRequestException("Document type must be UDYAM or SHOP_ACT.");
        }
        return type;
    }

    private String normalizeDocNumber(String docNumber) {
        String number = docNumber == null ? "" : docNumber.trim();
        if (!number.matches("^[A-Za-z0-9/\\-]{3,50}$")) {
            throw new BadRequestException(
                    "Enter a valid document number (3 to 50 letters, digits, / or -).");
        }
        return number;
    }

    private CheckedFile readAndCheck(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please choose a file.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException("File must be 2 MB or less.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Could not read the file.");
        }
        // Check the real file signature, not the browser-supplied type
        return new CheckedFile(bytes, detectContentType(bytes));
    }

    private String detectContentType(byte[] bytes) {
        if (startsWith(bytes, 0x25, 0x50, 0x44, 0x46)) return "application/pdf"; // %PDF
        if (startsWith(bytes, 0xFF, 0xD8, 0xFF)) return "image/jpeg";
        if (startsWith(bytes, 0x89, 0x50, 0x4E, 0x47)) return "image/png";
        throw new BadRequestException("Only PDF, JPG or PNG files are allowed.");
    }

    private boolean startsWith(byte[] bytes, int... signature) {
        if (bytes.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) {
            if ((bytes[i] & 0xFF) != signature[i]) return false;
        }
        return true;
    }

    private String extensionFor(String contentType) {
        return switch (contentType) {
            case "application/pdf" -> ".pdf";
            case "image/jpeg" -> ".jpg";
            default -> ".png";
        };
    }

    private record CheckedFile(byte[] bytes, String contentType) {
    }
}
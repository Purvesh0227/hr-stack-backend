package com.hrstack.hr_stack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

/**
 * Public self-register form (multipart).
 * Files are validated inside OrganizationDocumentService (PDF/JPG/PNG, 2 MB max).
 */
public class RegisterOrganizationRequest {

    @NotBlank(message = "Company name is required")
    @Size(max = 200, message = "Company name is too long")
    private String orgName;

    @NotBlank(message = "Owner first name is required")
    @Pattern(regexp = "^\\S+$", message = "First name must not contain spaces")
    @Size(max = 100, message = "First name is too long")
    private String ownerFirstName;

    @NotBlank(message = "Owner last name is required")
    @Pattern(regexp = "^\\S+$", message = "Last name must not contain spaces")
    @Size(max = 100, message = "Last name is too long")
    private String ownerLastName;

    @NotBlank(message = "Owner email is required")
    @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
            message = "invalid email format")
    @Size(max = 255, message = "Email is too long")
    private String ownerEmail;

    @NotBlank(message = "Udyam number is required")
    private String udyamNumber;

    @NotBlank(message = "Shop Act number is required")
    private String shopActNumber;

    private MultipartFile udyamFile;
    private MultipartFile shopActFile;

    public String getOrgName() { return orgName; }
    public void setOrgName(String orgName) { this.orgName = orgName; }

    public String getOwnerFirstName() { return ownerFirstName; }
    public void setOwnerFirstName(String ownerFirstName) { this.ownerFirstName = ownerFirstName; }

    public String getOwnerLastName() { return ownerLastName; }
    public void setOwnerLastName(String ownerLastName) { this.ownerLastName = ownerLastName; }

    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }

    public String getUdyamNumber() { return udyamNumber; }
    public void setUdyamNumber(String udyamNumber) { this.udyamNumber = udyamNumber; }

    public String getShopActNumber() { return shopActNumber; }
    public void setShopActNumber(String shopActNumber) { this.shopActNumber = shopActNumber; }

    public MultipartFile getUdyamFile() { return udyamFile; }
    public void setUdyamFile(MultipartFile udyamFile) { this.udyamFile = udyamFile; }

    public MultipartFile getShopActFile() { return shopActFile; }
    public void setShopActFile(MultipartFile shopActFile) { this.shopActFile = shopActFile; }
}
package com.hrstack.hr_stack.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;
import com.hrstack.hr_stack.enums.EmployeeStatus;


@Entity
@Table(name = "users",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = "email"),
                @UniqueConstraint(columnNames = "mobile")
        }
)
public class Employee {

    //UUID
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    //empId
    @Column(name = "emp_id", nullable = false,unique = true)
    private String empId;

    //FirstName
    @NotBlank(message = "First name is required")
    @Pattern(
            regexp = "^\\S+$",
            message = "First name must not contain spaces"
    )
    @Column(name = "first_name", nullable = false)
    private String firstName;

    //Lastname
    @NotBlank(message = "Last name is required")
    @Pattern(
            regexp = "^\\S+$",
            message = "Last name must not contain spaces"
    )
    @Column(name = "last_name", nullable = false)
    private String lastName;

    //email
    @NotBlank(message = "Email is required")
    @Pattern(
            regexp ="^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
            message = "invalid email format"
    )
    @Column(unique = true)
    private String email;

    //phone
    @NotBlank(message = "Mobile number is required")
    @Pattern(
            regexp = "^[0-9]{10}$",
            message = "Mobile number must be 10 digits"
    )
    @Column( name = "mobile",nullable = false)
    private String mobile;

    //password
    @NotBlank(message = "Password is required")
    @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#$%^&+=!.*_-]).{8,}$",
            message = "Password must be at least 8 characters and include an" +
                    " uppercase letter, a lowercase letter, a digit, and a special character"

    )
    @Column(nullable = false)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;


    //Role
    private String role;


    @Column(nullable = false)
    private String status = EmployeeStatus.PENDING.name();

    @Column(name = "profile_photo_object_key")
    private String profilePhotoObjectKey;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Long createdOn;

    @Column(name = "updated_on", nullable = false)
    private Long updatedOn;

    @OneToOne(mappedBy = "employee", cascade = CascadeType.ALL)
    private EmployeeDocument documents;


    // Google account linking
    @JsonIgnore
    @Column(name = "google_sub", unique = true)
    private String googleSub;

    @JsonIgnore
    @Column(name = "google_linked_on")
    private Long googleLinkedOn;

    @Column(name = "two_factor_enabled", nullable = false)
    private boolean twoFactorEnabled = true;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(columnDefinition = "TEXT")
    private String address;

    @Column(name = "emergency_contact_name", length = 120)
    private String emergencyContactName;

    @Column(name = "emergency_contact_phone", length = 15)
    private String emergencyContactPhone;

    @Column(name = "pan_number", length = 10)
    private String panNumber;

    @Column(name = "bank_account_number", length = 30)
    private String bankAccountNumber;

    @Column(name = "bank_ifsc_code", length = 20)
    private String bankIfscCode;

    @Column(name = "bank_name", length = 100)
    private String bankName;

    public Employee() {
    }

    public Employee(UUID id, String firstName, String lastName, String email, String mobile, String password, String role) {
        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.mobile = mobile;
        this.password = password;
        this.role = role;

    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getEmpId() {
        return empId;
    }

    public void setEmpId(String empId) {
        this.empId = empId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public EmployeeDocument getDocuments() {
        return documents;
    }

    public void setDocuments(EmployeeDocument documents) {
        this.documents = documents;
    }

    public String getProfilePhotoObjectKey() {
        return profilePhotoObjectKey;
    }

    public void setProfilePhotoObjectKey(String profilePhotoObjectKey) {
        this.profilePhotoObjectKey = profilePhotoObjectKey;
    }


    public Long getCreatedOn() {
        return createdOn;
    }

    public void setCreatedOn(Long createdOn) {
        this.createdOn = createdOn;
    }

    public Long getUpdatedOn() {
        return updatedOn;
    }

    public void setUpdatedOn(Long updatedOn) {
        this.updatedOn = updatedOn;
    }


    public String getGoogleSub() {
        return googleSub;
    }

    public void setGoogleSub(String googleSub) {
        this.googleSub = googleSub;
    }

    public Long getGoogleLinkedOn() {
        return googleLinkedOn;
    }

    public void setGoogleLinkedOn(Long googleLinkedOn) {
        this.googleLinkedOn = googleLinkedOn;
    }

    public boolean isTwoFactorEnabled() {
        return twoFactorEnabled;
    }

    public void setTwoFactorEnabled(boolean twoFactorEnabled) {
        this.twoFactorEnabled = twoFactorEnabled;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getEmergencyContactName() {
        return emergencyContactName;
    }

    public void setEmergencyContactName(String emergencyContactName) {
        this.emergencyContactName = emergencyContactName;
    }

    public String getEmergencyContactPhone() {
        return emergencyContactPhone;
    }

    public void setEmergencyContactPhone(String emergencyContactPhone) {
        this.emergencyContactPhone = emergencyContactPhone;
    }

    public String getPanNumber() {
        return panNumber;
    }

    public void setPanNumber(String panNumber) {
        this.panNumber = panNumber;
    }

    public String getBankAccountNumber() {
        return bankAccountNumber;
    }

    public void setBankAccountNumber(String bankAccountNumber) {
        this.bankAccountNumber = bankAccountNumber;
    }

    public String getBankIfscCode() {
        return bankIfscCode;
    }

    public void setBankIfscCode(String bankIfscCode) {
        this.bankIfscCode = bankIfscCode;
    }

    public String getBankName() {
        return bankName;
    }

    public void setBankName(String bankName) {
        this.bankName = bankName;
    }
}

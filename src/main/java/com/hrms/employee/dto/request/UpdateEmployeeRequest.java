package com.hrms.employee.dto.request;

import com.hrms.common.enums.*;
import jakarta.validation.constraints.*;
import lombok.*;
import java.time.LocalDate;

/**
 * Request DTO for updating an existing employee.
 * Employee code and work email are NOT updatable.
 * Auth user password and username are NOT updated here.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateEmployeeRequest {

    // ── Personal Info ─────────────────────────────────────────
    @NotBlank(message = "First name is required")
    @Size(max = 100)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "First name contains control or invisible characters")
    private String firstName;

    @NotBlank(message = "Arabic first name is required")
    @Size(max = 200)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Arabic first name contains control or invisible characters")
    private String firstNameAr;

    @Size(max = 100)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Middle name contains control or invisible characters")
    private String middleName;

    @Size(max = 200)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Arabic middle name contains control or invisible characters")
    private String middleNameAr;

    @Size(max = 100)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Fourth name contains control or invisible characters")
    private String fourthName;

    @Size(max = 200)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Arabic fourth name contains control or invisible characters")
    private String fourthNameAr;

    @NotBlank(message = "Last name is required")
    @Size(max = 100)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Last name contains control or invisible characters")
    private String lastName;

    @NotBlank(message = "Arabic last name is required")
    @Size(max = 200)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Arabic last name contains control or invisible characters")
    private String lastNameAr;

    @Size(max = 200, message = "Place of birth max 200 characters")
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Place of birth contains control or invisible characters")
    private String placeOfBirth;

    @Size(max = 1000, message = "Notes max 1000 characters")
    @Pattern(regexp = "^[\\p{L}\\p{M}\\p{N}\\p{P}\\p{S}\\p{Zs}\\n\\r]*$", message = "Notes contains control or invisible characters")
    private String notes;

    @NotNull(message = "Date of birth is required")
    @Past(message = "Date of birth must be in the past")
    private LocalDate dateOfBirth;

    @NotNull(message = "Gender is required")
    private Gender gender;

    private BloodGroup    bloodGroup;
    private MaritalStatus maritalStatus;

    /** A NATIONALITIES master id (optional); a newly chosen one must be active. */
    private Long nationalityId;

    /** A RELIGIONS master id (optional); a newly chosen one must be active. */
    private Long religionId;

    @Size(max = 500)
    private String profilePhotoUrl;

    // ── Contact ───────────────────────────────────────────────
    @Email
    @Size(max = 200)
    private String personalEmail;

    // workEmail is NOT included — cannot be changed after creation

    @Size(max = 30)
    @Pattern(regexp = "^$|^(?=(?:\\D*\\d){7,15}\\D*$)\\+?[0-9 ()\\-]+$", message = "Personal phone must be 7 to 15 digits; only +, spaces, hyphens and brackets are allowed")
    private String personalPhone;

    @Size(max = 30)
    @Pattern(regexp = "^$|^(?=(?:\\D*\\d){7,15}\\D*$)\\+?[0-9 ()\\-]+$", message = "Work phone must be 7 to 15 digits; only +, spaces, hyphens and brackets are allowed")
    private String workPhone;

    // ── Employment ────────────────────────────────────────────
    @NotNull(message = "Hire date is required")
    private LocalDate hireDate;

    private LocalDate probationEndDate;
    private LocalDate confirmationDate;

    @NotNull(message = "Employment type is required")
    private EmploymentType employmentType;

    @NotNull(message = "Employment status is required")
    private EmploymentStatus employmentStatus;

   
    private Long departmentId;

    private Long designationId;

    // ── Auth User role (updatable) ────────────────────────────
    @Pattern(regexp = "^(HR_ADMIN|HR_MANAGER|EMPLOYEE|GENERAL_MANAGER|CEO)$",
             message = "Role must be HR_ADMIN, HR_MANAGER, EMPLOYEE, GENERAL_MANAGER or CEO")
    private String role;

    /** The version the screen was loaded with. Required: a missing or stale version is refused (409). */
    private Long version;
}

package com.hrms.employee.dto.request;

import jakarta.validation.constraints.*;
import lombok.*;
import java.time.LocalDate;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class IdentityInfoRequest {

    @NotBlank(message = "National ID is required")
    @Size(max = 200, message = "National ID max 200 characters")
    private String nationalId;

    @Size(max = 40, message = "National ID type max 40 characters")
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "National ID type contains control or invisible characters")
    private String nationalIdType;

    private LocalDate nationalIdIssueDate;

    @Size(max = 80, message = "National ID issue place max 80 characters")
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "National ID issue place contains control or invisible characters")
    private String nationalIdIssuePlace;

    private LocalDate residenceDate;

    @Size(max = 80, message = "Place of residence max 80 characters")
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Place of residence contains control or invisible characters")
    private String residencePlace;

    private LocalDate residenceValidUntil;

    @NotBlank(message = "Passport number is required")
    @Size(max = 200, message = "Passport number max 200 characters")
    private String passportNumber;

    /** Optional; cannot be before the issue date. An expired ID can still be recorded. */
    private LocalDate nationalIdExpiryDate;

    /** Optional; cannot be in the future. */
    private LocalDate passportIssueDate;

    /** Optional; cannot be before the issue date. An expired passport can still be recorded. */
    private LocalDate passportExpiryDate;

    @Size(max = 80, message = "Passport issue place max 80 characters")
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Passport issue place contains control or invisible characters")
    private String passportIssuePlace;

    @Size(max = 200, message = "Tax ID max 200 characters")
    private String taxId;

    @Size(max = 200, message = "Social security number max 200 characters")
    private String socialSecurityNumber;

    @Size(max = 100, message = "Driving license number max 100 characters")
    private String drivingLicenseNumber;

    @Size(max = 100, message = "Visa number max 100 characters")
    private String visaNumber;

    @Size(max = 50, message = "Visa type max 50 characters")
    private String visaType;

    private LocalDate visaIssueDate;

    private LocalDate visaExpiryDate;

    @Size(max = 100, message = "Work permit number max 100 characters")
    private String workPermitNumber;

    private LocalDate workPermitExpiry;

    @Size(max = 100, message = "Biometric ID max 100 characters")
    private String biometricId;

    /** The version the screen was loaded with; required when changing an existing record (409 if it is stale). */
    private Long version;
}

package com.hrms.employee.dto.response;

import lombok.Builder;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Full employee detail response — used by the Angular view/detail page.
 * Includes data from EMPLOYEES + DEPARTMENTS + DESIGNATIONS tables.
 */
@Data
@Builder
public class EmployeeDetailResponse {

    // ── Identity ──────────────────────────────────────────────
    private Long   employeeId;
    private String employeeCode;

    // ── Name ─────────────────────────────────────────────────
    private String firstName;
    private String firstNameAr;
    private String middleName;
    private String middleNameAr;
    private String fourthName;
    private String fourthNameAr;
    private String lastName;
    private String lastNameAr;
    private String fullNameEn;
    private String fullNameAr;

    // ── Personal ──────────────────────────────────────────────
    private String    dateOfBirth;
    /** Date of birth plus the company's retirement age (YYYY-MM-DD, go-live list M6); absent without a date of birth. */
    private String    retirementDate;
    private String    placeOfBirth;
    /** HR notes; left out of the response when the employee reads their own record. */
    private String    notes;
    private String    gender;
    private String    bloodGroup;
    private String    maritalStatus;
    private Long      nationalityId;
    /** The nationality's English name from the master. */
    private String    nationality;
    private String    nationalityNameAr;
    private Long      religionId;
    /** The religion's English name from the master. */
    private String    religion;
    private String    religionNameAr;
    private String    profilePhotoUrl;

    // ── Contact ───────────────────────────────────────────────
    private String personalEmail;
    private String workEmail;
    private String personalPhone;
    private String workPhone;

    // ── Employment ────────────────────────────────────────────
    private String  hireDate;
    private String  probationEndDate;
    private String  confirmationDate;
    private String  employmentStatus;
    private String  employmentType;
    private Boolean isActive;

    // ── Department ────────────────────────────────────────────
    private Long   departmentId;
    private String departmentName;
    private String departmentCode;
    private String departmentNameAr;

    // ── Designation ───────────────────────────────────────────
    private Long   designationId;
    private String designationTitle;
    private String designationTitleAr;
    private String designationCode;
    private String gradeLevel;

    // ── Login account ─────────────────────────────────────────
    /** The linked login's role (HR_ADMIN / HR_MANAGER / EMPLOYEE); absent if the employee has no login. */
    private String role;

    // ── Audit ─────────────────────────────────────────────────
    /** Send this back on update; a stale value is refused with HTTP 409. */
    private Long version;
    private String createdBy;
    private String createdAt;
    private String updatedBy;
    private String updatedAt;
}
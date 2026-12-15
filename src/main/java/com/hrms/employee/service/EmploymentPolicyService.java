package com.hrms.employee.service;

import com.hrms.employee.dto.request.EmploymentPolicyRequest;
import com.hrms.employee.dto.response.EmploymentPolicyResponse;

import java.time.LocalDate;

/** The company's employment policy (go-live list M6): today only the retirement age. */
public interface EmploymentPolicyService {
    EmploymentPolicyResponse get();

    /** HR_ADMIN only (the controller). */
    EmploymentPolicyResponse update(EmploymentPolicyRequest request);

    /** Date of birth plus the retirement age; null without a date of birth. */
    LocalDate retirementDateOf(LocalDate dateOfBirth);
}

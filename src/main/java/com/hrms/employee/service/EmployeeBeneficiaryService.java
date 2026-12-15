package com.hrms.employee.service;

import com.hrms.employee.dto.request.BeneficiariesRequest;
import com.hrms.employee.dto.response.BeneficiariesResponse;

/** Beneficiaries of end-of-service and death benefits, chosen from the employee's family records (go-live list M4). */
public interface EmployeeBeneficiaryService {
    BeneficiariesResponse get(Long employeeId);

    /** Replaces the whole set; the shares must add up to exactly 100, or the list is empty. HR_ADMIN only (controller). */
    BeneficiariesResponse save(Long employeeId, BeneficiariesRequest request);
}

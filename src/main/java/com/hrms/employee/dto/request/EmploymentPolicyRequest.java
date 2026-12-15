package com.hrms.employee.dto.request;

import com.hrms.employee.entity.EmploymentPolicy;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class EmploymentPolicyRequest {

    @NotNull(message = "Retirement age is required")
    @Min(value = EmploymentPolicy.MIN_RETIREMENT_AGE, message = "Retirement age must be at least 50")
    @Max(value = EmploymentPolicy.MAX_RETIREMENT_AGE, message = "Retirement age must be at most 75")
    private Integer retirementAge;

    /** The version the screen was opened with (optimistic lock). Required. */
    private Long version;
}

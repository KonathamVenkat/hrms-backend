package com.hrms.employee.dto.response;

import lombok.Builder;
import lombok.Data;

@Data @Builder
public class EmploymentPolicyResponse {
    private Integer retirementAge;
    private Long version;
}

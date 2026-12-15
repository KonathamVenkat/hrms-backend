package com.hrms.employee.dto.response;

import lombok.*;

@Data @Builder
public class EmployeeEmergencyContactResponse {
    private Long id;
    private Long employeeId;
    private Long relationId;
    private String relationName;
    private String relationNameAr;
    private String fullName;
    private String fullNameAr;
    private String phone;
    private String altPhone;
    private Boolean isActive;
    private Long version;
}

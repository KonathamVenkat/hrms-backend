package com.hrms.employee.service;

import com.hrms.employee.dto.request.ExitDetailsRequest;
import com.hrms.employee.dto.response.ExitDetailsResponse;

/** Exit details of an employee (go-live list M5). Read: HR staff; change: HR_ADMIN (the controller). */
public interface EmployeeExitDetailsService {
    ExitDetailsResponse get(Long employeeId);

    ExitDetailsResponse save(Long employeeId, ExitDetailsRequest request);
}

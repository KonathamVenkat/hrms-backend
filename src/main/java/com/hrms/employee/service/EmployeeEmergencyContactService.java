package com.hrms.employee.service;

import com.hrms.employee.dto.request.EmployeeEmergencyContactRequest;
import com.hrms.employee.dto.response.EmployeeEmergencyContactResponse;

import java.util.List;

/** Emergency contact persons of one employee; at most two active. Writers are HR_ADMIN or the employee themself. */
public interface EmployeeEmergencyContactService {
    List<EmployeeEmergencyContactResponse> getAll(Long employeeId);
    EmployeeEmergencyContactResponse add(Long employeeId, EmployeeEmergencyContactRequest request);
    EmployeeEmergencyContactResponse update(Long employeeId, Long id, EmployeeEmergencyContactRequest request);
    void deactivate(Long employeeId, Long id);
    void activate(Long employeeId, Long id);
}

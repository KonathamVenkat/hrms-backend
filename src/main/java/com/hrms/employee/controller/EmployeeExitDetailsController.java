package com.hrms.employee.controller;

import com.hrms.common.dto.ApiResponse;
import com.hrms.employee.dto.request.ExitDetailsRequest;
import com.hrms.employee.dto.response.ExitDetailsResponse;
import com.hrms.employee.service.EmployeeExitDetailsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Exit details of one employee (go-live list M5): last working day, exit date, reason, clearance, rehire.
 * Read: HR_ADMIN and HR_MANAGER (the reason is sensitive, so not the employee). Change: HR_ADMIN only.
 */
@RestController
@RequestMapping("/api/v1/employees/{employeeId}/exit-details")
@RequiredArgsConstructor
public class EmployeeExitDetailsController {

    private final EmployeeExitDetailsService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'HR_MANAGER')")
    public ResponseEntity<ApiResponse<ExitDetailsResponse>> get(@PathVariable Long employeeId) {
        return ResponseEntity.ok(ApiResponse.success(service.get(employeeId)));
    }

    @PutMapping
    @PreAuthorize("hasRole('HR_ADMIN')")
    public ResponseEntity<ApiResponse<ExitDetailsResponse>> save(
            @PathVariable Long employeeId, @Valid @RequestBody ExitDetailsRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.save(employeeId, request)));
    }
}

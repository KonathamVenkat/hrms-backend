package com.hrms.employee.controller;

import com.hrms.auth.security.EmployeeAccessGuard;
import com.hrms.common.dto.ApiResponse;
import com.hrms.employee.dto.request.BeneficiariesRequest;
import com.hrms.employee.dto.response.BeneficiariesResponse;
import com.hrms.employee.service.EmployeeBeneficiaryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Beneficiaries of one employee (go-live list M4). Read: HR staff, or the employee for their own record.
 * Change: HR_ADMIN only (product owner, 2026-12-02), because the shares decide who is paid end-of-service benefits.
 */
@RestController
@RequestMapping("/api/v1/employees/{employeeId}/beneficiaries")
@RequiredArgsConstructor
public class EmployeeBeneficiaryController {

    private final EmployeeBeneficiaryService service;
    private final EmployeeAccessGuard accessGuard;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<BeneficiariesResponse>> get(@PathVariable Long employeeId) {
        accessGuard.assertSelfOrPrivileged(employeeId);
        return ResponseEntity.ok(ApiResponse.success(service.get(employeeId)));
    }

    @PutMapping
    @PreAuthorize("hasRole('HR_ADMIN')")
    public ResponseEntity<ApiResponse<BeneficiariesResponse>> save(
            @PathVariable Long employeeId, @Valid @RequestBody BeneficiariesRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.save(employeeId, request)));
    }
}

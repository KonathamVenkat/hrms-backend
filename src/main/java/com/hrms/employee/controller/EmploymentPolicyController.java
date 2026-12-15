package com.hrms.employee.controller;

import com.hrms.common.dto.ApiResponse;
import com.hrms.employee.dto.request.EmploymentPolicyRequest;
import com.hrms.employee.dto.response.EmploymentPolicyResponse;
import com.hrms.employee.service.EmploymentPolicyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** The company's employment policy (go-live list M6). Read: anyone signed in. Change: HR_ADMIN only. */
@RestController
@RequestMapping("/api/v1/employment-policy")
@RequiredArgsConstructor
public class EmploymentPolicyController {

    private final EmploymentPolicyService service;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<EmploymentPolicyResponse>> get() {
        return ResponseEntity.ok(ApiResponse.success(service.get()));
    }

    @PutMapping
    @PreAuthorize("hasRole('HR_ADMIN')")
    public ResponseEntity<ApiResponse<EmploymentPolicyResponse>> update(@Valid @RequestBody EmploymentPolicyRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.update(request)));
    }
}

package com.hrms.employee.controller;

import com.hrms.auth.security.EmployeeAccessGuard;
import com.hrms.common.dto.ApiResponse;
import com.hrms.employee.dto.request.EmployeeEmergencyContactRequest;
import com.hrms.employee.dto.response.EmployeeEmergencyContactResponse;
import com.hrms.employee.service.EmployeeEmergencyContactService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Emergency contact persons of one employee (go-live list M3). Read: HR staff, or the employee for their own record.
 * Write: HR_ADMIN, or the employee for their own record. At most two are active; a record is deactivated, never deleted.
 */
@RestController
@RequestMapping("/api/v1/employees/{employeeId}/emergency-contacts")
@RequiredArgsConstructor
public class EmployeeEmergencyContactController {

    private final EmployeeEmergencyContactService service;
    private final EmployeeAccessGuard accessGuard;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<EmployeeEmergencyContactResponse>>> getAll(@PathVariable Long employeeId) {
        accessGuard.assertSelfOrPrivileged(employeeId);
        return ResponseEntity.ok(ApiResponse.<List<EmployeeEmergencyContactResponse>>builder()
            .success(true).message("Emergency contacts fetched successfully")
            .data(service.getAll(employeeId)).statusCode(200).build());
    }

    @PostMapping
    @PreAuthorize("@employeeAccessGuard.isSelfOrAdmin(#employeeId)")
    public ResponseEntity<ApiResponse<EmployeeEmergencyContactResponse>> add(
            @PathVariable Long employeeId, @Valid @RequestBody EmployeeEmergencyContactRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<EmployeeEmergencyContactResponse>builder()
            .success(true).message("Emergency contact added successfully")
            .data(service.add(employeeId, request)).statusCode(201).build());
    }

    @PutMapping("/{id}")
    @PreAuthorize("@employeeAccessGuard.isSelfOrAdmin(#employeeId)")
    public ResponseEntity<ApiResponse<EmployeeEmergencyContactResponse>> update(@PathVariable Long employeeId,
            @PathVariable Long id, @Valid @RequestBody EmployeeEmergencyContactRequest request) {
        return ResponseEntity.ok(ApiResponse.<EmployeeEmergencyContactResponse>builder()
            .success(true).message("Emergency contact updated successfully")
            .data(service.update(employeeId, id, request)).statusCode(200).build());
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("@employeeAccessGuard.isSelfOrAdmin(#employeeId)")
    public ResponseEntity<ApiResponse<Void>> deactivate(@PathVariable Long employeeId, @PathVariable Long id) {
        service.deactivate(employeeId, id);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
            .success(true).message("Emergency contact deactivated").statusCode(200).build());
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("@employeeAccessGuard.isSelfOrAdmin(#employeeId)")
    public ResponseEntity<ApiResponse<Void>> activate(@PathVariable Long employeeId, @PathVariable Long id) {
        service.activate(employeeId, id);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
            .success(true).message("Emergency contact activated").statusCode(200).build());
    }
}

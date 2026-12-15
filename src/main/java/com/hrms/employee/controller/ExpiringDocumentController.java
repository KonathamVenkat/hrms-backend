package com.hrms.employee.controller;

import com.hrms.common.dto.ApiResponse;
import com.hrms.common.dto.PagedResponse;
import com.hrms.employee.dto.response.ExpiringDocumentResponse;
import com.hrms.employee.service.ExpiringDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * The HR dashboard's "Expiring soon" list (go-live list M7): national ID, passport, visa, work permit, residence and
 * contract dates of active employees, within 60 days or already past. HR_ADMIN and HR_MANAGER only.
 */
@RestController
@RequestMapping("/api/v1/employees/expiring-documents")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('HR_ADMIN', 'HR_MANAGER')")
public class ExpiringDocumentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ExpiringDocumentService service;

    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<ExpiringDocumentResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        return ResponseEntity.ok(ApiResponse.success(PagedResponse.from(service.list(pageable))));
    }
}

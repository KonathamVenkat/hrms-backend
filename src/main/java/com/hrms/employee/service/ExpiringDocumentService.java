package com.hrms.employee.service;

import com.hrms.employee.dto.response.ExpiringDocumentResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Documents of active employees expiring within the warning window, or already expired (go-live list M7). */
public interface ExpiringDocumentService {
    /** Days ahead that count as "expiring soon" (product owner, 2026-12-02; the identity tab uses the same). */
    int WARNING_DAYS = 60;

    Page<ExpiringDocumentResponse> list(Pageable pageable);
}

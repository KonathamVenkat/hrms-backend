package com.hrms.employee.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

/** One row of the HR dashboard's "Expiring soon" list (go-live list M7). */
@Data @Builder
public class ExpiringDocumentResponse {
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    /** NATIONAL_ID, PASSPORT, VISA, WORK_PERMIT, RESIDENCE or CONTRACT. */
    private String documentType;
    private LocalDate expiryDate;
    /** Days from today; negative once expired. */
    private Long daysLeft;
    private Boolean expired;
}

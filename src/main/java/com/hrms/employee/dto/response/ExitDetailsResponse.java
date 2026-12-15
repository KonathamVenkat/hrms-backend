package com.hrms.employee.dto.response;

import com.hrms.employee.enums.ClearanceStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

/** Exit details of one employee (go-live list M5), for HR staff only. */
@Data @Builder
public class ExitDetailsResponse {
    private Long employeeId;
    private LocalDate lastWorkingDate;
    private LocalDate exitDate;
    private String exitReason;
    private ClearanceStatus clearanceStatus;
    private Boolean eligibleForRehire;
    private Long version;
}

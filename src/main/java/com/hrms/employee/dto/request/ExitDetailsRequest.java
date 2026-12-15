package com.hrms.employee.dto.request;

import com.hrms.employee.enums.ClearanceStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/** Exit details of one employee (go-live list M5). Every field is optional; the whole set replaces the stored one. */
@Data
public class ExitDetailsRequest {

    /** Not after the exit date, not before the hire date. */
    private LocalDate lastWorkingDate;

    /** Not before the hire date. */
    private LocalDate exitDate;

    @Size(max = 500, message = "Exit reason max 500 characters")
    /** Line breaks are allowed (a multi-line note); other control and invisible characters are not. */
    @Pattern(regexp = "^[^\\p{Cf}\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]*$", message = "Exit reason contains control or invisible characters")
    private String exitReason;

    /** Defaults to PENDING when an exit date is set and no status is sent. */
    private ClearanceStatus clearanceStatus;

    private Boolean eligibleForRehire;

    /** The employee's version the screen was opened with (optimistic lock). Required. */
    private Long version;
}

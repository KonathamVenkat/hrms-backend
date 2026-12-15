package com.hrms.employee.dto.request;

import jakarta.validation.constraints.*;
import lombok.*;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class EmployeeEmergencyContactRequest {

    @NotNull(message = "Relation is required")
    private Long relationId;

    @NotBlank(message = "Name is required")
    @Size(max = 200)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Name contains control or invisible characters")
    private String fullName;

    @Size(max = 200)
    @Pattern(regexp = "^[^\\p{Cc}\\p{Cf}]*$", message = "Arabic name contains control or invisible characters")
    private String fullNameAr;

    @NotBlank(message = "Phone is required")
    @Size(max = 30)
    @Pattern(regexp = "^[0-9+() -]*$", message = "Phone may contain only digits, + ( ) - and spaces")
    private String phone;

    @Size(max = 30)
    @Pattern(regexp = "^[0-9+() -]*$", message = "Second phone may contain only digits, + ( ) - and spaces")
    private String altPhone;

    /** Required on update (optimistic lock); ignored on add. */
    private Long version;
}

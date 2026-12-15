package com.hrms.employee.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** The whole set of beneficiaries of one employee; it replaces the shares held before. An empty list clears them. */
@Data @NoArgsConstructor @AllArgsConstructor
public class BeneficiariesRequest {

    @NotNull(message = "shares is required")
    @Size(max = 50, message = "At most 50 beneficiaries")
    private List<@Valid @NotNull Share> shares = new ArrayList<>();

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Share {
        @NotNull(message = "Family member is required")
        private Long dependantId;

        @NotNull(message = "Share is required")
        @DecimalMin(value = "0.01", message = "A share must be more than 0%")
        @DecimalMax(value = "100", message = "A share cannot be more than 100%")
        @Digits(integer = 3, fraction = 2, message = "A share has at most two decimals")
        private BigDecimal sharePercent;
    }
}

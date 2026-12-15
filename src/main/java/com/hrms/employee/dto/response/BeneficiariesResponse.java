package com.hrms.employee.dto.response;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * The beneficiaries of one employee. {@code complete} is true only when the shares add up to exactly 100% and every
 * share holder is still an active, living family member; otherwise HR has to correct the set.
 */
@Data @Builder
public class BeneficiariesResponse {
    private List<Beneficiary> beneficiaries;
    private BigDecimal totalPercent;
    private Boolean complete;

    @Data @Builder
    public static class Beneficiary {
        private Long dependantId;
        private String firstName;
        private String middleName;
        private String lastName;
        private String fourthName;
        private String relationName;
        private String relationNameAr;
        private BigDecimal sharePercent;
        /** False when the family member was deactivated or marked deceased after the share was saved. */
        private Boolean eligible;
    }
}

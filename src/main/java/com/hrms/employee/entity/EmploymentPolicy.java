package com.hrms.employee.entity;

import com.hrms.common.audit.Auditable;
import jakarta.persistence.*;
import lombok.*;

/**
 * The company's employment policy, a single row (table EMPLOYMENT_POLICY, created by V36, go-live list M6).
 * {@code RETIREMENT_AGE} gives every employee's retirement date: date of birth plus this age.
 */
@Entity
@Table(name = "EMPLOYMENT_POLICY", schema = "HRMS")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EmploymentPolicy extends Auditable {

    /** CHK_EMPLOYMENT_POLICY_SINGLE_ROW allows only this id. */
    public static final Long SINGLE_ROW_ID = 1L;
    /** Used when the row is missing; also the value V36 inserts (product owner, 2026-12-02). */
    public static final int DEFAULT_RETIREMENT_AGE = 60;
    public static final int MIN_RETIREMENT_AGE = 50;
    public static final int MAX_RETIREMENT_AGE = 75;

    @Id
    @Column(name = "POLICY_ID", nullable = false)
    private Long id;

    @Column(name = "RETIREMENT_AGE", nullable = false)
    private Integer retirementAge;

    /** Optimistic lock: a stale writer gets HTTP 409. */
    @Version
    @Column(name = "VERSION", nullable = false)
    private Long version;
}

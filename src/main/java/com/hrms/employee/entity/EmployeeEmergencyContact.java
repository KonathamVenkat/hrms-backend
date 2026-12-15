package com.hrms.employee.entity;

import com.hrms.common.audit.Auditable;
import com.hrms.common.util.BooleanToNumberConverter;
import jakarta.persistence.*;
import lombok.*;

/**
 * Emergency contact person of an employee (table EMPLOYEE_EMERGENCY_CONTACTS, created by V36, go-live list M3).
 * At most {@code MAX_ACTIVE} are active per employee. Never deleted, only deactivated.
 */
@Entity
@Table(name = "EMPLOYEE_EMERGENCY_CONTACTS", schema = "HRMS")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EmployeeEmergencyContact extends Auditable {

    /** Active emergency contacts one employee may have (product owner, 2026-12-02). */
    public static final int MAX_ACTIVE = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "employee_emergency_contacts_seq")
    @SequenceGenerator(name = "employee_emergency_contacts_seq", sequenceName = "HRMS.SEQ_EMPLOYEE_EMERGENCY_CONTACTS", allocationSize = 1)
    @Column(name = "EMERGENCY_CONTACT_ID", nullable = false)
    private Long id;

    @Column(name = "EMPLOYEE_ID", nullable = false)
    private Long employeeId;

    @Column(name = "RELATION_ID", nullable = false)
    private Long relationId;

    @Column(name = "FULL_NAME", nullable = false, length = 200)
    private String fullName;

    @Column(name = "FULL_NAME_AR", columnDefinition = "NVARCHAR2(200)")
    private String fullNameAr;

    @Column(name = "PHONE", nullable = false, length = 30)
    private String phone;

    @Column(name = "ALT_PHONE", length = 30)
    private String altPhone;

    @Convert(converter = BooleanToNumberConverter.class)
    @Column(name = "IS_ACTIVE", nullable = false)
    private Boolean isActive;

    /** Optimistic lock: a stale writer gets HTTP 409. */
    @Version
    @Column(name = "VERSION", nullable = false)
    private Long version;
}

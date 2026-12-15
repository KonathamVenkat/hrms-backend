package com.hrms.employee.repository.projection;

/** One expiring (or expired) document of an active employee, read by {@code ExpiringDocumentRepository}. */
public interface ExpiringDocumentProjection {
    Long getEmployeeId();
    String getEmployeeCode();
    String getFirstName();
    String getLastName();
    /** NATIONAL_ID, PASSPORT, VISA, WORK_PERMIT, RESIDENCE or CONTRACT. */
    String getDocumentType();
    /** YYYY-MM-DD. */
    String getExpiryDate();
}

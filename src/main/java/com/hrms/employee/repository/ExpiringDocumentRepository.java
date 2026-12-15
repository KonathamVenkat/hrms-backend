package com.hrms.employee.repository;

import com.hrms.employee.entity.Employee;
import com.hrms.employee.repository.projection.ExpiringDocumentProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

/**
 * Documents of active employees that expire on or before {@code until} (expired ones included), soonest first
 * (go-live list M7). Native because it unions six date columns from two tables. Identity info has one row per
 * employee and job details one current row (IS_CURRENT = 1), so a document appears once. The date columns are not
 * indexed: the scan covers one row per employee (about 600), which is cheap; add indexes if headcount grows a lot.
 */
public interface ExpiringDocumentRepository extends Repository<Employee, Long> {

    String DOCUMENTS = """
        SELECT i.EMPLOYEE_ID AS employeeId, 'NATIONAL_ID' AS documentType, i.NATIONAL_ID_EXPIRY_DATE AS expires
          FROM HRMS.EMPLOYEE_IDENTITY_INFO i WHERE i.NATIONAL_ID_EXPIRY_DATE <= :until
        UNION ALL
        SELECT i.EMPLOYEE_ID, 'PASSPORT', i.PASSPORT_EXPIRY_DATE
          FROM HRMS.EMPLOYEE_IDENTITY_INFO i WHERE i.PASSPORT_EXPIRY_DATE <= :until
        UNION ALL
        SELECT i.EMPLOYEE_ID, 'VISA', i.VISA_EXPIRY_DATE
          FROM HRMS.EMPLOYEE_IDENTITY_INFO i WHERE i.VISA_EXPIRY_DATE <= :until
        UNION ALL
        SELECT i.EMPLOYEE_ID, 'WORK_PERMIT', i.WORK_PERMIT_EXPIRY
          FROM HRMS.EMPLOYEE_IDENTITY_INFO i WHERE i.WORK_PERMIT_EXPIRY <= :until
        UNION ALL
        SELECT i.EMPLOYEE_ID, 'RESIDENCE', i.RESIDENCE_VALID_UNTIL
          FROM HRMS.EMPLOYEE_IDENTITY_INFO i WHERE i.RESIDENCE_VALID_UNTIL <= :until
        UNION ALL
        SELECT j.EMPLOYEE_ID, 'CONTRACT', j.CONTRACT_END_DATE
          FROM HRMS.EMPLOYEE_JOB_DETAILS j WHERE j.IS_CURRENT = 1 AND j.CONTRACT_END_DATE <= :until
        """;

    @Query(value = "SELECT e.EMPLOYEE_ID AS employeeId, e.EMPLOYEE_CODE AS employeeCode, e.FIRST_NAME AS firstName,"
        + " e.LAST_NAME AS lastName, d.documentType AS documentType, TO_CHAR(d.expires, 'YYYY-MM-DD') AS expiryDate"
        + " FROM (" + DOCUMENTS + ") d JOIN HRMS.EMPLOYEES e ON e.EMPLOYEE_ID = d.employeeId"
        + " WHERE e.IS_ACTIVE = 1 ORDER BY d.expires, e.EMPLOYEE_ID, d.documentType",
        countQuery = "SELECT COUNT(*) FROM (" + DOCUMENTS + ") d JOIN HRMS.EMPLOYEES e ON e.EMPLOYEE_ID = d.employeeId"
        + " WHERE e.IS_ACTIVE = 1",
        nativeQuery = true)
    Page<ExpiringDocumentProjection> findExpiringBy(@Param("until") LocalDate until, Pageable pageable);
}

-- Fills EMPLOYEES.NATIONALITY_ID and RELIGION_ID from the old NATIONALITY / RELIGION text, for rows that have text but
-- no id yet. V34 does this once; the seed scripts (seed_*_employees.sql, seed_dept_heads_secretaries.sql) still write
-- the text, so run this after any of them. Safe to run any number of times: it never overwrites an id already set.
UPDATE HRMS.EMPLOYEES e
   SET e.NATIONALITY_ID = (SELECT n.NATIONALITY_ID FROM HRMS.NATIONALITIES n
                            WHERE UPPER(TRIM(n.NATIONALITIES_NAME)) = UPPER(TRIM(e.NATIONALITY)))
 WHERE e.NATIONALITY IS NOT NULL AND e.NATIONALITY_ID IS NULL;
UPDATE HRMS.EMPLOYEES e
   SET e.RELIGION_ID = (SELECT r.RELIGION_ID FROM HRMS.RELIGIONS r
                         WHERE UPPER(TRIM(r.RELIGIONS_NAME)) = UPPER(TRIM(e.RELIGION)))
 WHERE e.RELIGION IS NOT NULL AND e.RELIGION_ID IS NULL;
COMMIT;
-- What is still unmapped (text with no master of that name): add the master or fix the text, then run this again.
SELECT EMPLOYEE_CODE, NATIONALITY, RELIGION FROM HRMS.EMPLOYEES
 WHERE (NATIONALITY IS NOT NULL AND NATIONALITY_ID IS NULL) OR (RELIGION IS NOT NULL AND RELIGION_ID IS NULL);

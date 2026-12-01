-- V34: employee profile data quality (go-live review C2 and C7).
-- C2: the personal e-mail becomes optional (not every employee has one). It stays unique when given: Oracle's unique
--     constraint ignores NULLs, so many employees may have none.
-- C7: nationality and religion are stored as master ids instead of English text, so a renamed master entry keeps its
--     link and the screens can show the Arabic name. The id columns and their foreign keys (FK_EMP_NATIONALITY,
--     FK_EMP_RELIGION) already exist since V5, indexed by V26, but were never filled; this fills them from the
--     text: each employee gets the master with the same name (case and surrounding spaces ignored). Text with no
--     matching master is left unmapped and shows as empty until HR picks a value (db/sync_employee_master_ids.sql
--     lists those rows). The old NATIONALITY and RELIGION text columns are kept for one release for safety and are no
--     longer written by the app.
-- Not applied yet. Run by hand on HRMS with the backend stopped (Flyway is validate-only), then record it with
-- db/flyway_record_v34.sql. Rollback: db/rollback_V34.sql. Additive.
ALTER TABLE HRMS.EMPLOYEES MODIFY (PERSONAL_EMAIL NULL);
UPDATE HRMS.EMPLOYEES e
   SET e.NATIONALITY_ID = (SELECT n.NATIONALITY_ID FROM HRMS.NATIONALITIES n
                            WHERE UPPER(TRIM(n.NATIONALITIES_NAME)) = UPPER(TRIM(e.NATIONALITY)))
 WHERE e.NATIONALITY IS NOT NULL AND e.NATIONALITY_ID IS NULL;
UPDATE HRMS.EMPLOYEES e
   SET e.RELIGION_ID = (SELECT r.RELIGION_ID FROM HRMS.RELIGIONS r
                         WHERE UPPER(TRIM(r.RELIGIONS_NAME)) = UPPER(TRIM(e.RELIGION)))
 WHERE e.RELIGION IS NOT NULL AND e.RELIGION_ID IS NULL;
COMMIT;

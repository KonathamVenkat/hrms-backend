-- ROLLBACK of V34__employee_profile_data_quality.sql. Stop the backend first. Run as the HRMS user, by hand.
-- Makes PERSONAL_EMAIL required again, then removes V34 from Flyway's history.
-- NATIONALITY_ID and RELIGION_ID stay as filled (the columns belong to V5); the code from before V34 does not read them
-- and goes back to the old NATIONALITY / RELIGION text columns, which V34 kept. A nationality or religion chosen AFTER
-- V34 is therefore not shown by the old code.
-- PERSONAL_EMAIL cannot be made required while an employee has none: the block stops with an error saying how many,
-- and nothing is changed. Give those employees an e-mail first. Also remove the V34 file from db/migration AND go back
-- to the code from before it, or the app will not start. Safe to run twice.
DECLARE
  n NUMBER;
BEGIN
  SELECT COUNT(*) INTO n FROM HRMS.EMPLOYEES WHERE PERSONAL_EMAIL IS NULL;
  IF n > 0 THEN
    RAISE_APPLICATION_ERROR(-20001, n || ' employee(s) have no personal e-mail; give them one before rolling back V34.');
  END IF;
  SELECT COUNT(*) INTO n FROM user_tab_columns WHERE table_name = 'EMPLOYEES' AND column_name = 'PERSONAL_EMAIL' AND nullable = 'Y';
  IF n > 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE HRMS.EMPLOYEES MODIFY (PERSONAL_EMAIL NOT NULL)';
  END IF;
END;
/
DELETE FROM HRMS."flyway_schema_history" WHERE "version" = '34';
COMMIT;

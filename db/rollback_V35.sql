-- ROLLBACK of V35__passport_dates_and_place.sql. Stop the backend first. Run as the HRMS user, by hand.
-- Drops the passport issue date, expiry date and place of issue (every value entered is lost), then removes V35 from
-- Flyway's history. Also remove the V35 file from db/migration AND go back to the code from before it, or the app will
-- not start. Safe to run twice.
DECLARE
  n NUMBER;
BEGIN
  SELECT COUNT(*) INTO n FROM user_tab_columns WHERE table_name = 'EMPLOYEE_IDENTITY_INFO' AND column_name = 'PASSPORT_ISSUE_DATE';
  IF n > 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE HRMS.EMPLOYEE_IDENTITY_INFO DROP (PASSPORT_ISSUE_DATE, PASSPORT_EXPIRY_DATE, PASSPORT_ISSUE_PLACE)';
  END IF;
END;
/
DELETE FROM HRMS."flyway_schema_history" WHERE "version" = '35';
COMMIT;

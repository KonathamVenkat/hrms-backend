-- ROLLBACK of V36__employee_profile_go_live_details.sql (go-live list M2-M6). Stop the backend first. Run as the HRMS
-- user, by hand. Every value entered in these fields is LOST: national ID expiry dates, emergency contacts, beneficiary
-- shares, exit details and the retirement age. Then removes V36 from Flyway's history. Also remove the V36 file from
-- db/migration AND go back to the code from before it, or the app will not start. Safe to run twice.
DECLARE
  n NUMBER;
BEGIN
  -- M6: employment policy
  SELECT COUNT(*) INTO n FROM user_tables WHERE table_name = 'EMPLOYMENT_POLICY';
  IF n > 0 THEN EXECUTE IMMEDIATE 'DROP TABLE HRMS.EMPLOYMENT_POLICY PURGE'; END IF;

  -- M5: exit details
  SELECT COUNT(*) INTO n FROM user_tab_columns WHERE table_name = 'EMPLOYEES' AND column_name = 'EXIT_DATE';
  IF n > 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE HRMS.EMPLOYEES DROP (LAST_WORKING_DATE, EXIT_DATE, EXIT_REASON, CLEARANCE_STATUS, ELIGIBLE_FOR_REHIRE)';
  END IF;

  -- M4: beneficiary shares
  SELECT COUNT(*) INTO n FROM user_tab_columns WHERE table_name = 'EMPLOYEE_DEPENDENTS' AND column_name = 'BENEFICIARY_SHARE';
  IF n > 0 THEN EXECUTE IMMEDIATE 'ALTER TABLE HRMS.EMPLOYEE_DEPENDENTS DROP (BENEFICIARY_SHARE)'; END IF;

  -- M3: emergency contacts
  SELECT COUNT(*) INTO n FROM user_tables WHERE table_name = 'EMPLOYEE_EMERGENCY_CONTACTS';
  IF n > 0 THEN EXECUTE IMMEDIATE 'DROP TABLE HRMS.EMPLOYEE_EMERGENCY_CONTACTS PURGE'; END IF;
  SELECT COUNT(*) INTO n FROM user_sequences WHERE sequence_name = 'SEQ_EMPLOYEE_EMERGENCY_CONTACTS';
  IF n > 0 THEN EXECUTE IMMEDIATE 'DROP SEQUENCE HRMS.SEQ_EMPLOYEE_EMERGENCY_CONTACTS'; END IF;

  -- M2: national ID expiry
  SELECT COUNT(*) INTO n FROM user_tab_columns WHERE table_name = 'EMPLOYEE_IDENTITY_INFO' AND column_name = 'NATIONAL_ID_EXPIRY_DATE';
  IF n > 0 THEN EXECUTE IMMEDIATE 'ALTER TABLE HRMS.EMPLOYEE_IDENTITY_INFO DROP (NATIONAL_ID_EXPIRY_DATE)'; END IF;
END;
/
DELETE FROM HRMS."flyway_schema_history" WHERE "version" = '36';
COMMIT;

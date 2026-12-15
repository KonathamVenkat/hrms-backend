-- ROLLBACK of V37__one_active_gm_and_ceo.sql. Stop the backend first. Run as the HRMS user, by hand. No data is lost:
-- only the index goes, and the app still refuses a second General Manager or CEO. Then removes V37 from Flyway's
-- history. Also remove the V37 file from db/migration, or the app will not start. Safe to run twice.
DECLARE
  n NUMBER;
BEGIN
  SELECT COUNT(*) INTO n FROM user_indexes WHERE index_name = 'UQ_AUTH_USERS_ONE_GM_CEO';
  IF n > 0 THEN EXECUTE IMMEDIATE 'DROP INDEX HRMS.UQ_AUTH_USERS_ONE_GM_CEO'; END IF;
  DELETE FROM HRMS."flyway_schema_history" WHERE "version" = '37';
  COMMIT;
END;
/

-- Record V36__employee_profile_go_live_details.sql in Flyway's history, AFTER you have run that script by hand.
-- Run V35 and db/flyway_record_v35.sql first: the versions must be recorded in order.
-- The app only validates: with V36 in db/migration but not recorded it refuses to start.
-- Safe to run twice: the row is added only when this version is not recorded yet.
-- If the file is edited later, the app prints "-> Resolved locally : <number>" at startup; UPDATE this row's "checksum".
INSERT INTO HRMS."flyway_schema_history"
    ("installed_rank", "version", "description", "type", "script", "checksum", "installed_by", "execution_time", "success")
SELECT h.next_rank, '36', 'employee profile go live details', 'SQL', 'V36__employee_profile_go_live_details.sql', -806008335, 'HRMS', 0, 1
  FROM (SELECT MAX("installed_rank") + 1 AS next_rank FROM HRMS."flyway_schema_history") h
 WHERE NOT EXISTS (SELECT 1 FROM HRMS."flyway_schema_history" WHERE "version" = '36');
COMMIT;

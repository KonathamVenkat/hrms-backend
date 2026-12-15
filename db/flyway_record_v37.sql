-- Record V37__one_active_gm_and_ceo.sql in Flyway's history, AFTER you have run that script by hand.
-- V36 must already be recorded: the versions must be recorded in order.
-- The app only validates: with V37 in db/migration but not recorded it refuses to start.
-- Safe to run twice: the row is added only when this version is not recorded yet.
-- If the file is edited later, the app prints "-> Resolved locally : <number>" at startup; UPDATE this row's "checksum".
INSERT INTO HRMS."flyway_schema_history"
    ("installed_rank", "version", "description", "type", "script", "checksum", "installed_by", "execution_time", "success")
SELECT h.next_rank, '37', 'one active gm and ceo', 'SQL', 'V37__one_active_gm_and_ceo.sql', -1738103947, 'HRMS', 0, 1
  FROM (SELECT MAX("installed_rank") + 1 AS next_rank FROM HRMS."flyway_schema_history") h
 WHERE NOT EXISTS (SELECT 1 FROM HRMS."flyway_schema_history" WHERE "version" = '37');
COMMIT;

-- V37: at most one ACTIVE login with the GENERAL_MANAGER role and one with the CEO role (decided 2026-12-15).
-- The approval workflow sends General Manager and CEO steps to the one person holding the role. The app refuses a
-- second holder (ROLE_ALREADY_HELD); this index also stops two HR_ADMINs giving the role to two people at once.
-- Run by hand on HRMS with the backend stopped (Flyway is validate-only), then record it with
-- db/flyway_record_v37.sql. Rollback: db/rollback_V37.sql. Additive only.
--
-- Fails with ORA-01452 if two active logins already hold one of these roles. Check first; this must return no rows:
--   SELECT ROLE, COUNT(*) FROM HRMS.AUTH_USERS WHERE IS_ACTIVE = TRUE AND ROLE IN ('GENERAL_MANAGER','CEO')
--    GROUP BY ROLE HAVING COUNT(*) > 1;
-- Rows that are not active, or hold another role, give NULL and are not indexed, so they never clash.
CREATE UNIQUE INDEX HRMS.UQ_AUTH_USERS_ONE_GM_CEO ON HRMS.AUTH_USERS (
    CASE WHEN IS_ACTIVE = TRUE AND ROLE IN ('GENERAL_MANAGER', 'CEO') THEN ROLE END
);

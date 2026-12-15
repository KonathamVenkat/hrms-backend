-- V35: passport issue date, expiry date and place of issue on the identity details (go-live list M1). Until now only the
-- passport number was kept, so nobody could see when a passport runs out. All three are optional; the app checks that
-- the issue date is not in the future and the expiry is not before the issue date. The place follows the national ID
-- issue place (VARCHAR2 with CHAR semantics, 80 characters).
-- Not applied yet. Run by hand on HRMS with the backend stopped (Flyway is validate-only), then record it with
-- db/flyway_record_v35.sql. Rollback: db/rollback_V35.sql. Additive and nullable: every existing row stays valid.
ALTER TABLE HRMS.EMPLOYEE_IDENTITY_INFO ADD (
	PASSPORT_ISSUE_DATE  DATE,
	PASSPORT_EXPIRY_DATE DATE,
	PASSPORT_ISSUE_PLACE VARCHAR2(80 CHAR)
);

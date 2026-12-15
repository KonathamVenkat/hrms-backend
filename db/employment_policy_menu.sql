-- Admin Config > Employment Policy in the sidebar, for HR_ADMIN only (go-live list M6).
-- The screen is at /app/admin/employment-policy; it reads GET /api/v1/employment-policy and saves with PUT (HR_ADMIN).
-- Run AFTER V36 is applied and the new backend + frontend are deployed (the link does nothing before that).
-- SUB_MENU_ID and ROLE_RIGHTS_ID come from their sequences. Safe to run twice: each INSERT skips a row that exists.
-- Users who are signed in see the new link after they sign out and in again (the sidebar caches the menu).

INSERT INTO HRMS.SUB_MENU (SUB_MENU_CODE, SUB_MENU_NAME, SUB_MENU_ACTION, SUB_MENU_TYPE, MAIN_MENU_ID, SORT_ORDER, IS_ACTIVE)
SELECT 'ADMIN_EMPLOYMENT_POLICY', 'Employment Policy', '/app/admin/employment-policy', 1, 112, 7, 1
  FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM HRMS.SUB_MENU WHERE SUB_MENU_CODE = 'ADMIN_EMPLOYMENT_POLICY');
-- Expect: 1 row inserted (0 on a second run).

INSERT INTO HRMS.ROLE_RIGHTS (ROLE_ID, MAIN_MENU_ID, MENU_ID, CAN_VIEW, CAN_CREATE, CAN_EDIT, CAN_DELETE)
SELECT r.ROLE_ID, 112, s.SUB_MENU_ID, 1, 0, 1, 0
  FROM HRMS.ROLES r, HRMS.SUB_MENU s
 WHERE r.ROLE_NAME = 'HR_ADMIN'
   AND s.SUB_MENU_CODE = 'ADMIN_EMPLOYMENT_POLICY'
   AND NOT EXISTS (SELECT 1 FROM HRMS.ROLE_RIGHTS x WHERE x.ROLE_ID = r.ROLE_ID AND x.MENU_ID = s.SUB_MENU_ID);
-- Expect: 1 row inserted (0 on a second run).

COMMIT;

-- To undo:
-- DELETE FROM HRMS.ROLE_RIGHTS WHERE MENU_ID IN (SELECT SUB_MENU_ID FROM HRMS.SUB_MENU WHERE SUB_MENU_CODE = 'ADMIN_EMPLOYMENT_POLICY');
-- DELETE FROM HRMS.SUB_MENU WHERE SUB_MENU_CODE = 'ADMIN_EMPLOYMENT_POLICY';
-- COMMIT;

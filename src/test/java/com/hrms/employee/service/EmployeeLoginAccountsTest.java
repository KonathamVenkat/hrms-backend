package com.hrms.employee.service;

import com.hrms.auth.entity.AuthUser;
import com.hrms.auth.repository.AuthUserRepository;
import com.hrms.auth.repository.RefreshTokenRepository;
import com.hrms.common.enums.UserRole;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.employee.entity.Employee;
import com.hrms.employee.service.impl.EmployeeLoginAccounts;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

class EmployeeLoginAccountsTest {

    private final AuthUserRepository authUsers = mock(AuthUserRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final EmployeeLoginAccounts accounts = new EmployeeLoginAccounts(authUsers, mock(PasswordEncoder.class), refreshTokens);

    @Test
    void anUnknownRoleIsRejectedInsteadOfIgnored() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> accounts.changeRole(Employee.builder().id(5L).build(), "SUPERUSER"));
        assertEquals("INVALID_ROLE", ex.getRuleCode());
        verifyNoInteractions(authUsers);
    }

    private static AuthUser login(long userId, long employeeId, UserRole role) {
        return AuthUser.builder().userId(userId).employeeId(employeeId).role(role).isActive(true).build();
    }

    @Test
    void leavingEndsEverySessionAndComingBackNeedsANewPassword() {
        AuthUser user = login(77, 5, UserRole.EMPLOYEE);
        user.setIsLocked(true);
        user.setFailedAttempts(3);
        user.setMustChangePassword(0);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(user));

        accounts.setActive(5L, false, "admin");
        assertFalse(user.getIsActive());
        assertEquals(0, user.getMustChangePassword()); // leaving changes no credential, it only revokes the sessions
        verify(refreshTokens).revokeAllByUserId(77L);

        accounts.setActive(5L, true, "admin");
        assertTrue(user.getIsActive());
        assertEquals(1, user.getMustChangePassword());
        assertEquals(0, user.getFailedAttempts());
        assertFalse(user.getIsLocked());
        verify(refreshTokens, org.mockito.Mockito.times(2)).revokeAllByUserId(77L);
    }

    @Test
    void roleChangeReportsWhetherAnythingChanged() {
        AuthUser user = login(77, 5, UserRole.EMPLOYEE);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(user));
        Employee employee = Employee.builder().id(5L).build();

        assertFalse(accounts.changeRole(employee, "EMPLOYEE"));
        assertTrue(accounts.changeRole(employee, "HR_MANAGER"));
        assertEquals(UserRole.HR_MANAGER, user.getRole());
    }

    @Test
    void aRoleChangeEndsEverySessionButAnUnchangedRoleDoesNot() {
        AuthUser user = login(77, 5, UserRole.HR_ADMIN);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(user));
        Employee employee = Employee.builder().id(5L).build();

        accounts.changeRole(employee, "HR_ADMIN");
        verifyNoInteractions(refreshTokens);

        accounts.changeRole(employee, "EMPLOYEE");
        verify(refreshTokens).revokeAllByUserId(77L);
    }

    // ── One active General Manager and one active CEO ────────

    @Test
    void makingASecondActiveGeneralManagerIsRefused() {
        AuthUser target = login(77, 5, UserRole.EMPLOYEE);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(target));
        when(authUsers.findActiveByRoleForUpdate(UserRole.GENERAL_MANAGER)).thenReturn(List.of(login(78, 6, UserRole.GENERAL_MANAGER)));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> accounts.changeRole(Employee.builder().id(5L).build(), "GENERAL_MANAGER"));

        assertEquals("ROLE_ALREADY_HELD", ex.getRuleCode());
        assertEquals(UserRole.EMPLOYEE, target.getRole());
        verifyNoInteractions(refreshTokens);
    }

    @Test
    void theCeoRoleCanBeGivenWhenNobodyActiveHoldsIt() {
        AuthUser target = login(77, 5, UserRole.EMPLOYEE);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(target));
        when(authUsers.findActiveByRoleForUpdate(UserRole.CEO)).thenReturn(List.of());

        assertTrue(accounts.changeRole(Employee.builder().id(5L).build(), "CEO"));
        assertEquals(UserRole.CEO, target.getRole());
    }

    @Test
    void creatingASecondCeoIsRefusedBeforeTheLoginIsSaved() {
        when(authUsers.findActiveByRoleForUpdate(UserRole.CEO)).thenReturn(List.of(login(78, 6, UserRole.CEO)));
        var request = new com.hrms.employee.dto.request.CreateEmployeeRequest();
        request.setFirstName("A");
        request.setLastName("B");
        request.setUsername("ab");
        request.setPassword("x");

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> accounts.create(Employee.builder().id(5L).build(), request, UserRole.CEO, "ab@x"));

        assertEquals("ROLE_ALREADY_HELD", ex.getRuleCode());
        org.mockito.Mockito.verify(authUsers, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void bringingBackAFormerGeneralManagerWhileAnotherIsActiveIsRefused() {
        AuthUser former = login(77, 5, UserRole.GENERAL_MANAGER);
        former.setIsActive(false);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(former));
        when(authUsers.findActiveByRoleForUpdate(UserRole.GENERAL_MANAGER)).thenReturn(List.of(login(78, 6, UserRole.GENERAL_MANAGER)));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> accounts.setActive(5L, true, "admin"));

        assertEquals("ROLE_ALREADY_HELD", ex.getRuleCode());
        assertFalse(former.getIsActive());
    }

    @Test
    void whenTheDatabaseIndexCatchesASimultaneousSecondCeoItReadsAsRoleAlreadyHeld() {
        AuthUser target = login(77, 5, UserRole.EMPLOYEE);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(target));
        when(authUsers.findActiveByRoleForUpdate(UserRole.CEO)).thenReturn(List.of()); // the other one is not committed yet
        when(authUsers.saveAndFlush(target)).thenThrow(new org.springframework.dao.DataIntegrityViolationException(
            "ORA-00001: unique constraint (HRMS.UQ_AUTH_USERS_ONE_GM_CEO) violated"));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> accounts.changeRole(Employee.builder().id(5L).build(), "CEO"));

        assertEquals("ROLE_ALREADY_HELD", ex.getRuleCode());
        verifyNoInteractions(refreshTokens);
    }

    @Test
    void otherRolesAreNotLimitedToOneHolder() {
        AuthUser target = login(77, 5, UserRole.EMPLOYEE);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(target));

        assertTrue(accounts.changeRole(Employee.builder().id(5L).build(), "HR_MANAGER"));
        org.mockito.Mockito.verify(authUsers, org.mockito.Mockito.never()).findActiveByRoleForUpdate(UserRole.HR_MANAGER);
    }

    @Test
    void onlyAnHrAdminIsCheckedForTheLastAdminRule() {
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(login(77, 5, UserRole.HR_MANAGER)));

        accounts.requireAnotherActiveAdmin(5L); // a manager can always be deactivated

        org.mockito.Mockito.verify(authUsers, org.mockito.Mockito.never()).findActiveByRoleForUpdate(UserRole.HR_ADMIN);
    }

    @Test
    void theLastAdminIsRefusedAndAnAdminWithAPeerIsNot() {
        AuthUser target = login(77, 5, UserRole.HR_ADMIN);
        AuthUser peer = login(78, 6, UserRole.HR_ADMIN);
        when(authUsers.findByEmployeeId(5L)).thenReturn(Optional.of(target));

        when(authUsers.findActiveByRoleForUpdate(UserRole.HR_ADMIN)).thenReturn(List.of(target));
        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> accounts.requireAnotherActiveAdmin(5L));
        assertEquals("LAST_HR_ADMIN", ex.getRuleCode());

        when(authUsers.findActiveByRoleForUpdate(UserRole.HR_ADMIN)).thenReturn(List.of(target, peer));
        accounts.requireAnotherActiveAdmin(5L); // no exception
    }
}

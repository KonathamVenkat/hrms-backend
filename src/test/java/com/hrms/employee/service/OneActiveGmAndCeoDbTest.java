package com.hrms.employee.service;

import com.hrms.auth.entity.AuthUser;
import com.hrms.auth.repository.AuthUserRepository;
import com.hrms.common.enums.UserRole;
import com.hrms.employee.DatabaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** V37 on a real Oracle: at most one active General Manager and one active CEO login. */
@Transactional
class OneActiveGmAndCeoDbTest extends DatabaseTest {

    @Autowired AuthUserRepository authUsers;

    private AuthUser login(String tag, UserRole role, boolean active) {
        return AuthUser.builder()
            .username("v37-" + tag).email("v37-" + tag + "@example.test").passwordHash("x")
            .fullNameEn("V37 " + tag).role(role).isActive(active).build();
    }

    @Test
    void aSecondActiveCeoIsRefusedByTheIndex() {
        authUsers.saveAndFlush(login("ceo1", UserRole.CEO, true));

        DataIntegrityViolationException ex = assertThrows(DataIntegrityViolationException.class,
            () -> authUsers.saveAndFlush(login("ceo2", UserRole.CEO, true)));
        assertTrue(String.valueOf(ex.getMostSpecificCause().getMessage()).contains("UQ_AUTH_USERS_ONE_GM_CEO"),
            "the app recognises the clash by the index name");
    }

    @Test
    void oneGeneralManagerAndOneCeoTogether_plusFormerHoldersAndOtherRoles_areAllowed() {
        assertDoesNotThrow(() -> {
            authUsers.saveAndFlush(login("gm", UserRole.GENERAL_MANAGER, true));
            authUsers.saveAndFlush(login("ceo", UserRole.CEO, true));
            authUsers.saveAndFlush(login("old-gm", UserRole.GENERAL_MANAGER, false));
            authUsers.saveAndFlush(login("mgr1", UserRole.HR_MANAGER, true));
            authUsers.saveAndFlush(login("mgr2", UserRole.HR_MANAGER, true));
        });
    }
}

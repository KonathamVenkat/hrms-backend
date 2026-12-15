package com.hrms.employee.service;

import com.hrms.auth.service.AuditTrail;
import com.hrms.auth.entity.AuthUser;
import com.hrms.auth.repository.AuthUserRepository;
import com.hrms.auth.security.EmployeeAccessGuard;
import com.hrms.common.enums.EmploymentStatus;
import com.hrms.common.enums.UserRole;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.DuplicateResourceException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.dto.request.CreateEmployeeRequest;
import com.hrms.employee.dto.request.UpdateEmployeeRequest;
import com.hrms.employee.entity.Employee;
import com.hrms.employee.mapper.EmployeeMapper;
import com.hrms.employee.repository.EmployeeRepository;
import com.hrms.employee.service.impl.EmployeeLoginAccounts;
import com.hrms.employee.service.impl.EmployeeServiceImpl;
import com.hrms.employee.service.impl.WorkEmailGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Locks in the access-control and lifecycle rules of {@link EmployeeServiceImpl}:
 * who may mint elevated roles, how exits are recorded, and what a deactivated employee can do.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmployeeServiceImplTest {

    @Mock EmployeeRepository employeeRepository;
    @Mock EmployeeMapper employeeMapper;
    @Mock AuthUserRepository authUserRepository;
    @Mock com.hrms.auth.repository.RefreshTokenRepository refreshTokens;
    @Mock AuditTrail audit;
    @Mock PasswordEncoder passwordEncoder;
    @Mock EmployeeAccessGuard accessGuard;
    @Mock com.hrms.employee.repository.EmployeeJobDetailsRepository jobDetails;
    @Mock com.hrms.employee.service.DepartmentHeadService departmentHeads;
    @Mock com.hrms.employee.service.DepartmentSecretaryService departmentSecretaries;
    @Mock com.hrms.employee.service.OrganisationService organisationService;
    @Mock com.hrms.employee.repository.NationalityRepository nationalities;
    @Mock com.hrms.employee.repository.ReligionRepository religions;
    @Mock com.hrms.employee.service.EmploymentPolicyService employmentPolicy;

    EmployeeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new EmployeeServiceImpl(
            employeeRepository, employeeMapper, accessGuard,
            new WorkEmailGenerator(employeeRepository, authUserRepository, "nilepet.com"),
            new EmployeeLoginAccounts(authUserRepository, passwordEncoder, refreshTokens),
            jobDetails, audit, departmentHeads, departmentSecretaries, organisationService,
            nationalities, religions, employmentPolicy);
    }

    @Test
    void searchEscapesLikeWildcardsAndIgnoresRequestedSort() {
        when(employeeRepository.findAllWithFilters(any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(org.springframework.data.domain.Page.empty());
        var req = com.hrms.employee.dto.request.EmployeeFilterRequest.builder()
            .keyword("50%_a\\b").sortBy("bogus; DROP").sortDir("desc").page(0).size(500).build();

        service.getEmployees(req);

        var keyword  = org.mockito.ArgumentCaptor.forClass(String.class);
        var pageable = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(employeeRepository).findAllWithFilters(keyword.capture(), any(), any(), any(), any(), any(), pageable.capture());
        assertEquals("50\\%\\_a\\\\b", keyword.getValue());
        assertTrue(pageable.getValue().getSort().isUnsorted());
        assertEquals(100, pageable.getValue().getPageSize());
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(String username, String role) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                username, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private CreateEmployeeRequest createRequest(String role, String password) {
        return CreateEmployeeRequest.builder()
            .firstName("Sara").firstNameAr("سارة").lastName("Khan").lastNameAr("خان")
            .personalEmail("sara@example.com").workEmail("sara.khan@nilepet.com")
            .username("sara.khan").password(password).role(role)
            .employmentStatus(EmploymentStatus.PROBATION)
            .build();
    }

    private Employee employee(long id, EmploymentStatus status, boolean active) {
        return Employee.builder()
            .id(id).firstName("A").lastName("B").personalEmail("a@example.com")
            .employmentStatus(status).isActive(active).version(0L).build();
    }

    private UpdateEmployeeRequest updateRequest() {
        return UpdateEmployeeRequest.builder()
            .firstName("A").firstNameAr("ا").lastName("B").lastNameAr("ب")
            .personalEmail("a@example.com")
            .employmentStatus(EmploymentStatus.ACTIVE)
            .version(0L)
            .build();
    }

    // ── Create ──────────────────────────────────────────────

    @Test
    void hrManagerCannotCreateAnElevatedAccount() {
        loginAs("manager", "HR_MANAGER");

        assertThrows(AccessDeniedException.class,
            () -> service.createEmployee(createRequest("HR_ADMIN", "Str0ngPass")));

        verify(employeeRepository, never()).saveAndFlush(any());
        verify(authUserRepository, never()).save(any());
    }

    @Test
    void hrManagerCannotCreateAPeerManagerAccountEither() {
        loginAs("manager", "HR_MANAGER");
        assertThrows(AccessDeniedException.class,
            () -> service.createEmployee(createRequest("HR_MANAGER", "Str0ngPass")));
    }

    @Test
    void unknownRoleIsRejected() {
        loginAs("admin", "HR_ADMIN");
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.createEmployee(createRequest("SUPERUSER", "Str0ngPass")));
        assertEquals("INVALID_ROLE", ex.getRuleCode());
    }

    @Test
    void weakPasswordIsRejectedBeforeAnythingIsWritten() {
        loginAs("manager", "HR_MANAGER");
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.createEmployee(createRequest("EMPLOYEE", "alllowercase")));
        assertEquals("PASSWORD_POLICY", ex.getRuleCode());
        verify(employeeRepository, never()).saveAndFlush(any());
    }

    @Test
    void usernameUniquenessIgnoresCase() {
        loginAs("manager", "HR_MANAGER");
        when(authUserRepository.existsByUsernameIgnoreCase("sara.khan")).thenReturn(true);

        assertThrows(DuplicateResourceException.class,
            () -> service.createEmployee(createRequest("EMPLOYEE", "Str0ngPass")));
        verify(employeeRepository, never()).saveAndFlush(any());
    }

    @Test
    void newEmployeeCannotStartAsTerminated() {
        loginAs("manager", "HR_MANAGER");
        CreateEmployeeRequest req = createRequest("EMPLOYEE", "Str0ngPass");
        req.setEmploymentStatus(EmploymentStatus.TERMINATED);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.createEmployee(req));
        assertEquals("INVALID_INITIAL_STATUS", ex.getRuleCode());
    }

    // ── Update ──────────────────────────────────────────────

    @Test
    void deactivatedEmployeeCannotBeEdited() {
        when(employeeRepository.findById(5L))
            .thenReturn(Optional.of(employee(5, EmploymentStatus.TERMINATED, false)));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.updateEmployee(5L, updateRequest()));
        assertEquals("EMP_INACTIVE", ex.getRuleCode());
    }

    @Test
    void exitStatusCannotBeSetThroughAPlainUpdate() {
        when(employeeRepository.findById(5L))
            .thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));
        UpdateEmployeeRequest req = updateRequest();
        req.setEmploymentStatus(EmploymentStatus.TERMINATED);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.updateEmployee(5L, req));
        assertEquals("USE_DEACTIVATE_FOR_EXIT", ex.getRuleCode());
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void exitedEmployeeCannotBeMovedBackToActiveByUpdate() {
        when(employeeRepository.findById(5L))
            .thenReturn(Optional.of(employee(5, EmploymentStatus.RESIGNED, true)));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.updateEmployee(5L, updateRequest()));
        assertEquals("INVALID_STATUS_TRANSITION", ex.getRuleCode());
    }


    @Test
    void anEditFromAStaleScreenIsRefused() {
        loginAs("admin", "HR_ADMIN");
        Employee e = employee(5, EmploymentStatus.ACTIVE, true);
        e.setVersion(3L);
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        UpdateEmployeeRequest req = updateRequest();
        req.setVersion(2L);              // the screen was loaded before someone else saved

        assertThrows(org.springframework.dao.OptimisticLockingFailureException.class,
            () -> service.updateEmployee(5L, req));
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void anHrManagerCannotEditAnAdministratorsRecord() {
        loginAs("manager", "HR_MANAGER");
        when(employeeRepository.findById(5L))
            .thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(
            AuthUser.builder().employeeId(5L).role(UserRole.HR_ADMIN).build()));

        assertThrows(AccessDeniedException.class, () -> service.updateEmployee(5L, updateRequest()));
        verify(employeeRepository, never()).save(any());
    }
    @Test
    void hrManagerCannotChangeARole() {
        loginAs("manager", "HR_MANAGER");
        Employee e = employee(5, EmploymentStatus.ACTIVE, true);
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        UpdateEmployeeRequest req = updateRequest();
        req.setRole("HR_ADMIN");

        assertThrows(AccessDeniedException.class, () -> service.updateEmployee(5L, req));
        verify(authUserRepository, never()).save(any());
    }

    @Test
    void hrAdminCannotRemoveTheirOwnAdminRole() {
        loginAs("admin", "HR_ADMIN");
        Employee e = employee(5, EmploymentStatus.ACTIVE, true);
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        when(accessGuard.currentEmployeeId()).thenReturn(5L);
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(
            AuthUser.builder().employeeId(5L).role(UserRole.HR_ADMIN).build()));
        UpdateEmployeeRequest req = updateRequest();
        req.setRole("EMPLOYEE");

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.updateEmployee(5L, req));
        assertEquals("CANNOT_DEMOTE_SELF", ex.getRuleCode());
    }

    // ── Deactivate ──────────────────────────────────────────


    @Test
    void cannotDeactivateAManagerWhoStillHasActiveReports() {
        loginAs("admin", "HR_ADMIN");
        when(employeeRepository.findByIdAndIsActive(5L, true))
            .thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));
        when(accessGuard.currentEmployeeId()).thenReturn(1L);
        when(jobDetails.countActiveReportsOf(5L)).thenReturn(3L);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.deactivateEmployee(5L, EmploymentStatus.RESIGNED));
        assertEquals("HAS_ACTIVE_REPORTS", ex.getRuleCode());
        verify(employeeRepository, never()).softDeleteById(anyLong(), anyString());
    }
    @Test
    void cannotDeactivateYourOwnAccount() {
        loginAs("admin", "HR_ADMIN");
        when(employeeRepository.findByIdAndIsActive(5L, true))
            .thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));
        when(accessGuard.currentEmployeeId()).thenReturn(5L);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.deactivateEmployee(5L, EmploymentStatus.TERMINATED));
        assertEquals("CANNOT_DEACTIVATE_SELF", ex.getRuleCode());
        verify(employeeRepository, never()).softDeleteById(anyLong(), anyString());
    }

    @Test
    void exitStatusMustBeANonEmployedStatus() {
        loginAs("admin", "HR_ADMIN");
        when(employeeRepository.findByIdAndIsActive(5L, true))
            .thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));
        when(accessGuard.currentEmployeeId()).thenReturn(1L);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.deactivateEmployee(5L, EmploymentStatus.ACTIVE));
        assertEquals("INVALID_EXIT_STATUS", ex.getRuleCode());
    }

    @Test
    void deactivationRecordsTheExitStatusAndRevokesTheLogin() {
        loginAs("admin", "HR_ADMIN");
        Employee e = employee(5, EmploymentStatus.ACTIVE, true);
        AuthUser login = AuthUser.builder().userId(77L).employeeId(5L).isActive(true).build();
        when(employeeRepository.findByIdAndIsActive(5L, true)).thenReturn(Optional.of(e));
        when(accessGuard.currentEmployeeId()).thenReturn(1L);
        when(employeeRepository.softDeleteById(5L, "admin")).thenReturn(1);
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(login));

        service.deactivateEmployee(5L, EmploymentStatus.RESIGNED);

        assertEquals(EmploymentStatus.RESIGNED, e.getEmploymentStatus());
        assertFalse(login.getIsActive());
        verify(authUserRepository).save(login);
        verify(refreshTokens).revokeAllByUserId(77L); // every session issued before the exit ends with it
        verify(departmentHeads).clearHeadOf(5L, null);
        verify(departmentSecretaries).clearSecretaryOf(5L, null);
        verify(organisationService).clearManagerOf(5L);
    }

    @Test
    void deactivatingAnUnknownOrAlreadyInactiveEmployeeIsNotFound() {
        loginAs("admin", "HR_ADMIN");
        when(employeeRepository.findByIdAndIsActive(5L, true)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
            () -> service.deactivateEmployee(5L, null));
    }

    // ── Reactivate ──────────────────────────────────────────

    @Test
    void activeEmployeeCannotBeReactivated() {
        when(employeeRepository.findById(5L))
            .thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.reactivateEmployee(5L));
        assertEquals("EMP_ALREADY_ACTIVE", ex.getRuleCode());
    }

    @Test
    void rehireRestoresActiveStatusAndTheLogin() {
        loginAs("admin", "HR_ADMIN");
        Employee e = employee(5, EmploymentStatus.TERMINATED, false);
        AuthUser login = AuthUser.builder().employeeId(5L).isActive(false).build();
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(login));

        service.reactivateEmployee(5L);

        assertTrue(e.getIsActive());
        assertEquals(EmploymentStatus.ACTIVE, e.getEmploymentStatus());
        assertTrue(login.getIsActive());
    }

    @Test
    void aRehireStartsFromCleanCredentials_andItsAuditNamesTheRestoredRole() {
        loginAs("admin", "HR_ADMIN");
        Employee e = employee(5, EmploymentStatus.TERMINATED, false);
        AuthUser login = AuthUser.builder().userId(77L).employeeId(5L).isActive(false).role(UserRole.HR_MANAGER)
            .isLocked(true).failedAttempts(4).mustChangePassword(0).lockTime(java.time.LocalDateTime.now()).build();
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(login));

        service.reactivateEmployee(5L);

        assertTrue(login.getIsActive());
        assertEquals(1, login.getMustChangePassword());      // a new password is chosen at the first sign-in
        assertEquals(0, login.getFailedAttempts());
        assertFalse(login.getIsLocked());
        assertNull(login.getLockTime());
        verify(refreshTokens).revokeAllByUserId(77L);          // nothing issued before the exit works again
        verify(audit).record("EMPLOYEE_REACTIVATED", "EMPLOYEE", 5L, "login role HR_MANAGER restored; password change required");
    }

    @Test
    void theLastActiveHrAdminCannotBeDeactivated() {
        loginAs("admin", "HR_ADMIN");
        AuthUser onlyAdmin = AuthUser.builder().userId(77L).employeeId(5L).isActive(true).role(UserRole.HR_ADMIN).build();
        when(employeeRepository.findByIdAndIsActive(5L, true)).thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));
        when(accessGuard.currentEmployeeId()).thenReturn(1L);
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(onlyAdmin));
        when(authUserRepository.findActiveByRoleForUpdate(UserRole.HR_ADMIN)).thenReturn(List.of(onlyAdmin));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.deactivateEmployee(5L, EmploymentStatus.RESIGNED));

        assertEquals("LAST_HR_ADMIN", ex.getRuleCode());
        verify(employeeRepository, never()).softDeleteById(any(), any());
        verifyNoInteractions(refreshTokens);
    }

    @Test
    void anHrAdminCanBeDeactivatedWhenAnotherActiveAdminRemains() {
        loginAs("admin", "HR_ADMIN");
        AuthUser target = AuthUser.builder().userId(77L).employeeId(5L).isActive(true).role(UserRole.HR_ADMIN).build();
        AuthUser other = AuthUser.builder().userId(78L).employeeId(1L).isActive(true).role(UserRole.HR_ADMIN).build();
        when(employeeRepository.findByIdAndIsActive(5L, true)).thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));
        when(accessGuard.currentEmployeeId()).thenReturn(1L);
        when(employeeRepository.softDeleteById(5L, "admin")).thenReturn(1);
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(target));
        when(authUserRepository.findActiveByRoleForUpdate(UserRole.HR_ADMIN)).thenReturn(List.of(target, other));

        service.deactivateEmployee(5L, EmploymentStatus.RESIGNED);

        assertFalse(target.getIsActive());
        verify(refreshTokens).revokeAllByUserId(77L);
    }

    @Test
    void anEditWithoutAVersionIsRefused() {
        loginAs("admin", "HR_ADMIN");
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(employee(5, EmploymentStatus.ACTIVE, true)));
        UpdateEmployeeRequest req = updateRequest();
        req.setVersion(null);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> service.updateEmployee(5L, req));

        assertEquals("VERSION_REQUIRED", ex.getRuleCode());
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void changingOnlyTheRoleStillMovesTheEmployeeVersion_soAStaleFormCannotOverwriteIt() {
        loginAs("admin", "HR_ADMIN");
        Employee e = employee(5, EmploymentStatus.ACTIVE, true);
        AuthUser login = AuthUser.builder().userId(77L).employeeId(5L).isActive(true).role(UserRole.EMPLOYEE).build();
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(login));
        when(accessGuard.currentEmployeeId()).thenReturn(1L);
        UpdateEmployeeRequest req = updateRequest();
        req.setRole("HR_MANAGER");

        try {
            service.updateEmployee(5L, req);
        } catch (RuntimeException ignored) {
            // the detail read at the end is not set up here; only the writes matter
        }

        assertEquals(UserRole.HR_MANAGER, login.getRole());
        verify(employeeRepository, times(2)).save(e);          // the second save touches the row so its version moves
        assertNotNull(e.getUpdatedAt());
    }

    @Test
    void anEditThatDoesNotSendThePhotoAddressKeepsTheStoredOne() {
        loginAs("admin", "HR_ADMIN");
        Employee e = employee(5, EmploymentStatus.ACTIVE, true);
        e.setProfilePhotoUrl("/api/v1/employees/5/photo?v=1700000000000");
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));

        try {
            service.updateEmployee(5L, updateRequest());
        } catch (RuntimeException ignored) {
            // the detail read at the end is not set up here; only the writes matter
        }

        assertEquals("/api/v1/employees/5/photo?v=1700000000000", e.getProfilePhotoUrl());
    }

    @Test
    void anExplicitBlankPhotoAddressStillClearsIt_andAForeignOneIsStillRefused() {
        loginAs("admin", "HR_ADMIN");
        Employee e = employee(5, EmploymentStatus.ACTIVE, true);
        e.setProfilePhotoUrl("/api/v1/employees/5/photo?v=1700000000000");
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        UpdateEmployeeRequest blank = updateRequest();
        blank.setProfilePhotoUrl("");

        try {
            service.updateEmployee(5L, blank);
        } catch (RuntimeException ignored) {
            // the detail read at the end is not set up here; only the writes matter
        }
        assertNull(e.getProfilePhotoUrl());

        UpdateEmployeeRequest foreign = updateRequest();
        foreign.setProfilePhotoUrl("//evil.example/p.png");
        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> service.updateEmployee(5L, foreign));
        assertEquals("INVALID_PHOTO_URL", ex.getRuleCode());
    }

    // ── Audit of edits and role changes ─────────────────────

    /** An employee row that already holds exactly what {@link #updateRequest()} sends. */
    private Employee unchangedEmployee() {
        Employee e = employee(5, EmploymentStatus.ACTIVE, true);
        e.setFirstNameAr("ا");
        e.setLastNameAr("ب");
        return e;
    }

    private void runUpdate(UpdateEmployeeRequest req) {
        try {
            service.updateEmployee(5L, req);
        } catch (RuntimeException ignored) {
            // the detail read at the end is not set up here; only the writes matter
        }
    }

    @Test
    void anEditIsAuditedWithTheChangedFieldNames_butNotTheirValues() {
        loginAs("admin", "HR_ADMIN");
        Employee e = unchangedEmployee();
        e.setEmploymentStatus(EmploymentStatus.PROBATION);
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        UpdateEmployeeRequest req = updateRequest();
        req.setFirstName("Zainab");
        req.setPersonalPhone("+211 912 345 678");

        runUpdate(req);

        var detail = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(audit).record(eq("EMPLOYEE_UPDATED"), eq("EMPLOYEE"), eq(5L), detail.capture());
        assertTrue(detail.getValue().contains("firstName"), detail.getValue());
        assertTrue(detail.getValue().contains("personalPhone"), detail.getValue());
        assertTrue(detail.getValue().contains("employmentStatus PROBATION -> ACTIVE"), detail.getValue());
        assertFalse(detail.getValue().contains("Zainab"), "values are personal data and stay out of the audit trail");
        assertFalse(detail.getValue().contains("912"), "values are personal data and stay out of the audit trail");
        assertFalse(detail.getValue().contains("lastName"), "an unchanged field is not listed");
    }

    @Test
    void anEditThatChangesNothingIsNotAudited() {
        loginAs("admin", "HR_ADMIN");
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(unchangedEmployee()));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));

        runUpdate(updateRequest());

        verify(audit, never()).record(eq("EMPLOYEE_UPDATED"), any(), any(), any());
    }

    @Test
    void aRoleChangeIsAuditedWithTheOldAndTheNewRole() {
        loginAs("admin", "HR_ADMIN");
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(unchangedEmployee()));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        AuthUser login = AuthUser.builder().userId(77L).employeeId(5L).isActive(true).role(UserRole.EMPLOYEE).build();
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(login));
        when(accessGuard.currentEmployeeId()).thenReturn(1L);
        UpdateEmployeeRequest req = updateRequest();
        req.setRole("HR_ADMIN");

        runUpdate(req);

        verify(audit).record("EMPLOYEE_ROLE_CHANGED", "EMPLOYEE", 5L, "login role EMPLOYEE -> HR_ADMIN");
    }

    @Test
    void sendingTheSameRoleAgainIsNotAuditedAsAChange() {
        loginAs("admin", "HR_ADMIN");
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(unchangedEmployee()));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        AuthUser login = AuthUser.builder().userId(77L).employeeId(5L).isActive(true).role(UserRole.EMPLOYEE).build();
        when(authUserRepository.findByEmployeeId(5L)).thenReturn(Optional.of(login));
        when(accessGuard.currentEmployeeId()).thenReturn(1L);
        UpdateEmployeeRequest req = updateRequest();
        req.setRole("EMPLOYEE");

        runUpdate(req);

        verify(audit, never()).record(eq("EMPLOYEE_ROLE_CHANGED"), any(), any(), any());
    }

    // ── Personal e-mail is optional ─────────────────────────

    @Test
    void anEmployeeCanBeCreatedWithoutAPersonalEmail() {
        loginAs("admin", "HR_ADMIN");
        org.springframework.test.util.ReflectionTestUtils.setField(service, "entityManager", mock(jakarta.persistence.EntityManager.class));
        var saved = org.mockito.ArgumentCaptor.forClass(Employee.class);
        when(employeeRepository.saveAndFlush(saved.capture())).thenAnswer(i -> {
            Employee e = i.getArgument(0);
            e.setId(9L);
            return e;
        });
        CreateEmployeeRequest req = createRequest("EMPLOYEE", "Str0ngPass");
        req.setPersonalEmail("  ");

        service.createEmployee(req);

        assertNull(saved.getValue().getPersonalEmail());
        verify(employeeRepository, never()).existsByPersonalEmailIgnoreCase(any());
    }

    @Test
    void anEditCanClearThePersonalEmail_andTheChangeIsAudited() {
        loginAs("admin", "HR_ADMIN");
        Employee e = unchangedEmployee();
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        UpdateEmployeeRequest req = updateRequest();
        req.setPersonalEmail(null);

        runUpdate(req);

        assertNull(e.getPersonalEmail());
        verify(employeeRepository, never()).existsByPersonalEmailIgnoreCaseAndIdNot(any(), any());
        verify(audit).record(eq("EMPLOYEE_UPDATED"), eq("EMPLOYEE"), eq(5L), contains("personalEmail"));
    }

    @Test
    void anEmployeeWithoutAPersonalEmailCanBeGivenOne() {
        loginAs("admin", "HR_ADMIN");
        Employee e = unchangedEmployee();
        e.setPersonalEmail(null);
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        UpdateEmployeeRequest req = updateRequest();
        req.setPersonalEmail(" New@Example.com ");

        runUpdate(req);

        assertEquals("new@example.com", e.getPersonalEmail());
        verify(employeeRepository).existsByPersonalEmailIgnoreCaseAndIdNot("new@example.com", 5L);
    }

    // ── Nationality and religion come from their masters ─────

    private void masters(long nationalityId, boolean nationalityActive, long religionId, boolean religionActive) {
        when(nationalities.findById(nationalityId)).thenReturn(Optional.of(
            com.hrms.employee.entity.Nationality.builder().id(nationalityId).isActive(nationalityActive).build()));
        when(religions.findById(religionId)).thenReturn(Optional.of(
            com.hrms.employee.entity.Religion.builder().id(religionId).isActive(religionActive).build()));
    }

    @Test
    void aNewEmployeeTakesTheChosenNationalityAndReligionIds() {
        loginAs("admin", "HR_ADMIN");
        org.springframework.test.util.ReflectionTestUtils.setField(service, "entityManager", mock(jakarta.persistence.EntityManager.class));
        var saved = org.mockito.ArgumentCaptor.forClass(Employee.class);
        when(employeeRepository.saveAndFlush(saved.capture())).thenAnswer(i -> {
            Employee e = i.getArgument(0);
            e.setId(9L);
            return e;
        });
        masters(3L, true, 4L, true);
        CreateEmployeeRequest req = createRequest("EMPLOYEE", "Str0ngPass");
        req.setNationalityId(3L);
        req.setReligionId(4L);

        service.createEmployee(req);

        assertEquals(3L, saved.getValue().getNationalityId());
        assertEquals(4L, saved.getValue().getReligionId());
    }

    @Test
    void anInactiveOrUnknownNationalityOrReligionIsRefused() {
        loginAs("admin", "HR_ADMIN");
        masters(3L, false, 4L, false);
        when(nationalities.findById(99L)).thenReturn(Optional.empty());

        CreateEmployeeRequest inactive = createRequest("EMPLOYEE", "Str0ngPass");
        inactive.setNationalityId(3L);
        assertEquals("NATIONALITY_INVALID",
            assertThrows(BusinessRuleException.class, () -> service.createEmployee(inactive)).getRuleCode());

        CreateEmployeeRequest unknown = createRequest("EMPLOYEE", "Str0ngPass");
        unknown.setNationalityId(99L);
        assertEquals("NATIONALITY_INVALID",
            assertThrows(BusinessRuleException.class, () -> service.createEmployee(unknown)).getRuleCode());

        CreateEmployeeRequest religion = createRequest("EMPLOYEE", "Str0ngPass");
        religion.setReligionId(4L);
        assertEquals("RELIGION_INVALID",
            assertThrows(BusinessRuleException.class, () -> service.createEmployee(religion)).getRuleCode());
        verify(employeeRepository, never()).saveAndFlush(any());
    }

    @Test
    void anEditMayKeepANationalityThatWasSinceDeactivated_butNotPickOne() {
        loginAs("admin", "HR_ADMIN");
        Employee e = unchangedEmployee();
        e.setNationalityId(3L);
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        masters(3L, false, 4L, false);
        UpdateEmployeeRequest keep = updateRequest();
        keep.setNationalityId(3L);

        runUpdate(keep);
        assertEquals(3L, e.getNationalityId());
        verify(nationalities, never()).findById(any());

        UpdateEmployeeRequest pick = updateRequest();
        pick.setReligionId(4L);
        assertEquals("RELIGION_INVALID",
            assertThrows(BusinessRuleException.class, () -> service.updateEmployee(5L, pick)).getRuleCode());
    }

    @Test
    void aChangedNationalityIsNamedInTheAuditTrail() {
        loginAs("admin", "HR_ADMIN");
        Employee e = unchangedEmployee();
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(e));
        when(employeeRepository.save(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
        masters(3L, true, 4L, true);
        UpdateEmployeeRequest req = updateRequest();
        req.setNationalityId(3L);

        runUpdate(req);

        assertEquals(3L, e.getNationalityId());
        verify(audit).record(eq("EMPLOYEE_UPDATED"), eq("EMPLOYEE"), eq(5L), contains("nationalityId"));
    }

    @Test
    void creatingAnAccountIsAuditedWithItsRoleButNotItsPassword() {
        loginAs("manager", "HR_MANAGER");
        org.springframework.test.util.ReflectionTestUtils.setField(service, "entityManager", mock(jakarta.persistence.EntityManager.class));
        when(employeeRepository.saveAndFlush(any(Employee.class))).thenAnswer(i -> {
            Employee saved = i.getArgument(0);
            saved.setId(9L);
            return saved;
        });

        service.createEmployee(createRequest("EMPLOYEE", "Str0ngPass"));

        var detail = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(audit).record(eq("EMPLOYEE_CREATED"), eq("EMPLOYEE"), eq(9L), detail.capture());
        assertEquals("login role EMPLOYEE", detail.getValue());
        assertFalse(detail.getValue().contains("Str0ngPass"));
    }

    // ── Retirement date on the profile (go-live list M6) ──

    @Test
    void theProfileCarriesTheRetirementDate_fromTheDateOfBirthAndTheCompanyPolicy() {
        var p = mock(com.hrms.employee.repository.projection.EmployeeDetailProjection.class);
        when(p.getDateOfBirth()).thenReturn("1990-07-04");
        when(employeeRepository.findDetailById(5L)).thenReturn(java.util.Optional.of(p));
        when(employmentPolicy.retirementDateOf(java.time.LocalDate.of(1990, 7, 4))).thenReturn(java.time.LocalDate.of(2050, 7, 4));

        assertEquals("2050-07-04", service.getEmployeeById(5L).getRetirementDate());
    }

    @Test
    void withoutADateOfBirthThereIsNoRetirementDate() {
        var p = mock(com.hrms.employee.repository.projection.EmployeeDetailProjection.class);
        when(employeeRepository.findDetailById(5L)).thenReturn(java.util.Optional.of(p));

        assertNull(service.getEmployeeById(5L).getRetirementDate());
        verifyNoInteractions(employmentPolicy);
    }
}

package com.hrms.employee.service;

import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BadRequestException;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.dto.request.ExitDetailsRequest;
import com.hrms.employee.dto.response.ExitDetailsResponse;
import com.hrms.employee.entity.Employee;
import com.hrms.employee.enums.ClearanceStatus;
import com.hrms.employee.repository.EmployeeRepository;
import com.hrms.employee.service.impl.EmployeeExitDetailsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Exit details (go-live list M5): HR records when and why someone left, clearance and rehire. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmployeeExitDetailsServiceTest {

    private static final long EMP = 10L;

    @Mock EmployeeRepository employeeRepository;
    @Mock AuditTrail audit;

    EmployeeExitDetailsServiceImpl service;
    Employee employee;

    @BeforeEach
    void setUp() {
        service = new EmployeeExitDetailsServiceImpl(employeeRepository, audit);
        employee = new Employee();
        employee.setHireDate(LocalDate.of(2020, 1, 15));
        employee.setVersion(4L);
        employee.setIsActive(false); // exit paperwork often comes after the deactivation
        when(employeeRepository.findById(EMP)).thenReturn(Optional.of(employee));
        when(employeeRepository.saveAndFlush(any(Employee.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static ExitDetailsRequest request(LocalDate lastDay, LocalDate exitDate) {
        ExitDetailsRequest r = new ExitDetailsRequest();
        r.setLastWorkingDate(lastDay);
        r.setExitDate(exitDate);
        r.setExitReason("  Moved abroad ");
        r.setEligibleForRehire(true);
        r.setVersion(4L);
        return r;
    }

    @Test
    void save_storesTrimmedValues_defaultsClearanceToPending_andAuditsFieldNamesOnly() {
        ExitDetailsResponse r = service.save(EMP, request(LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 30)));

        assertEquals(LocalDate.of(2026, 11, 28), employee.getLastWorkingDate());
        assertEquals(LocalDate.of(2026, 11, 30), employee.getExitDate());
        assertEquals("Moved abroad", employee.getExitReason());
        assertEquals(ClearanceStatus.PENDING, employee.getClearanceStatus());
        assertTrue(employee.getEligibleForRehire());
        assertEquals(ClearanceStatus.PENDING, r.getClearanceStatus());
        verify(audit).record(eq("EMPLOYEE_EXIT_DETAILS_SAVED"), eq("EMPLOYEE"), eq(EMP),
            argThat((String d) -> d.contains("exitReason") && !d.contains("abroad")));
    }

    @Test
    void save_keepsAnExplicitClearanceStatus() {
        ExitDetailsRequest req = request(null, LocalDate.of(2026, 11, 30));
        req.setClearanceStatus(ClearanceStatus.CLEARED);

        assertEquals(ClearanceStatus.CLEARED, service.save(EMP, req).getClearanceStatus());
    }

    @Test
    void save_withoutAnExitDateLeavesClearanceEmpty() {
        ExitDetailsRequest req = request(null, null);

        service.save(EMP, req);

        assertNull(employee.getClearanceStatus());
    }

    @Test
    void save_theLastWorkingDayCannotBeAfterTheExitDate_butTheSameDayIsFine() {
        assertEquals("EXIT_DATES_ORDER", assertThrows(BusinessRuleException.class,
            () -> service.save(EMP, request(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 30)))).getRuleCode());

        assertDoesNotThrow(() -> service.save(EMP, request(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30))));
    }

    @Test
    void save_neitherDateCanBeBeforeTheHireDate() {
        assertEquals("EXIT_BEFORE_HIRE", assertThrows(BusinessRuleException.class,
            () -> service.save(EMP, request(null, LocalDate.of(2020, 1, 14)))).getRuleCode());
        assertEquals("EXIT_BEFORE_HIRE", assertThrows(BusinessRuleException.class,
            () -> service.save(EMP, request(LocalDate.of(2019, 12, 31), null))).getRuleCode());
    }

    @Test
    void save_needsTheCurrentVersion() {
        ExitDetailsRequest noVersion = request(null, null);
        noVersion.setVersion(null);
        ExitDetailsRequest stale = request(null, null);
        stale.setVersion(3L);

        assertThrows(BadRequestException.class, () -> service.save(EMP, noVersion));
        assertThrows(OptimisticLockingFailureException.class, () -> service.save(EMP, stale));
        verify(employeeRepository, never()).saveAndFlush(any());
    }

    @Test
    void anUnknownEmployeeIsNotFound() {
        when(employeeRepository.findById(EMP)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.get(EMP));
        assertThrows(ResourceNotFoundException.class, () -> service.save(EMP, request(null, null)));
    }
}

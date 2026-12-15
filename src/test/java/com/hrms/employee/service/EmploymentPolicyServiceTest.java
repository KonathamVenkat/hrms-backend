package com.hrms.employee.service;

import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BadRequestException;
import com.hrms.employee.dto.request.EmploymentPolicyRequest;
import com.hrms.employee.dto.response.EmploymentPolicyResponse;
import com.hrms.employee.entity.EmploymentPolicy;
import com.hrms.employee.repository.EmploymentPolicyRepository;
import com.hrms.employee.service.impl.EmploymentPolicyServiceImpl;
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

/** The company's retirement age (go-live list M6): one row, HR_ADMIN changes it, default 60. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmploymentPolicyServiceTest {

    @Mock EmploymentPolicyRepository repository;
    @Mock AuditTrail audit;

    EmploymentPolicyServiceImpl service;
    EmploymentPolicy policy;

    @BeforeEach
    void setUp() {
        service = new EmploymentPolicyServiceImpl(repository, audit);
        policy = EmploymentPolicy.builder().id(EmploymentPolicy.SINGLE_ROW_ID).retirementAge(60).version(2L).build();
        when(repository.findById(EmploymentPolicy.SINGLE_ROW_ID)).thenReturn(Optional.of(policy));
        when(repository.saveAndFlush(any(EmploymentPolicy.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static EmploymentPolicyRequest request(int age, Long version) {
        EmploymentPolicyRequest r = new EmploymentPolicyRequest();
        r.setRetirementAge(age);
        r.setVersion(version);
        return r;
    }

    @Test
    void retirementDateIsTheDateOfBirthPlusTheRetirementAge() {
        assertEquals(LocalDate.of(2050, 7, 4), service.retirementDateOf(LocalDate.of(1990, 7, 4)));
    }

    @Test
    void aLeapDayBirthdayRetiresOnTheLastDayOfFebruary() {
        assertEquals(LocalDate.of(2051, 2, 28), service.retirementDateOf(LocalDate.of(1991, 2, 28)));
        assertEquals(LocalDate.of(2052, 2, 29), service.retirementDateOf(LocalDate.of(1992, 2, 29)));
        policy.setRetirementAge(61);
        assertEquals(LocalDate.of(2053, 2, 28), service.retirementDateOf(LocalDate.of(1992, 2, 29)));
    }

    @Test
    void noDateOfBirthMeansNoRetirementDate() {
        assertNull(service.retirementDateOf(null));
    }

    @Test
    void withoutTheRowTheDefaultOfSixtyApplies() {
        when(repository.findById(EmploymentPolicy.SINGLE_ROW_ID)).thenReturn(Optional.empty());

        assertEquals(60, service.get().getRetirementAge());
        assertEquals(LocalDate.of(2050, 1, 1), service.retirementDateOf(LocalDate.of(1990, 1, 1)));
    }

    @Test
    void update_changesTheAge_andAuditsOldAndNew() {
        EmploymentPolicyResponse r = service.update(request(65, 2L));

        assertEquals(65, r.getRetirementAge());
        verify(audit).record(eq("EMPLOYMENT_POLICY_UPDATED"), eq("EMPLOYMENT_POLICY"), eq(1L),
            argThat((String d) -> d.contains("60 -> 65")));
    }

    @Test
    void update_needsTheCurrentVersion() {
        assertThrows(BadRequestException.class, () -> service.update(request(65, null)));
        assertThrows(OptimisticLockingFailureException.class, () -> service.update(request(65, 1L)));
        verify(repository, never()).saveAndFlush(any());
    }
}

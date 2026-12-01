package com.hrms.employee.service.impl;

import com.hrms.common.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** An employee is at least 18 and at most 70 years old on the hire date (HR decision, 2026-12-01). */
class EmployeeRulesAgeTest {

    private static final LocalDate HIRED = LocalDate.of(2026, 9, 1);

    private void check(LocalDate born) {
        EmployeeRules.validateEmploymentDates(born, HIRED, null, null);
    }

    @Test
    void eighteenOnTheHireDateIsAccepted_aDayYoungerIsNot() {
        assertDoesNotThrow(() -> check(LocalDate.of(2008, 9, 1)));
        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> check(LocalDate.of(2008, 9, 2)));
        assertEquals("AGE_AT_HIRE", ex.getRuleCode());
    }

    @Test
    void seventyOnTheHireDateIsAccepted_seventyOneIsNot() {
        assertDoesNotThrow(() -> check(LocalDate.of(1956, 9, 2)));   // 69, turns 70 the next day
        assertDoesNotThrow(() -> check(LocalDate.of(1955, 9, 2)));   // 70 years and 364 days
        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> check(LocalDate.of(1955, 9, 1)));
        assertEquals("AGE_AT_HIRE", ex.getRuleCode());
    }

    @Test
    void aChildOrAnImpossibleAgeIsRefused() {
        assertThrows(BusinessRuleException.class, () -> check(LocalDate.of(2021, 1, 1)));
        assertThrows(BusinessRuleException.class, () -> check(LocalDate.of(1906, 1, 1)));
    }

    @Test
    void aLeapDayBirthdayTurnsEighteenOnTheFirstOfMarch() {
        EmployeeRules.validateEmploymentDates(LocalDate.of(2008, 2, 29), LocalDate.of(2026, 3, 1), null, null);
        assertThrows(BusinessRuleException.class,
            () -> EmployeeRules.validateEmploymentDates(LocalDate.of(2008, 2, 29), LocalDate.of(2026, 2, 27), null, null));
    }

    @Test
    void withoutBothDatesThereIsNothingToCheck() {
        assertDoesNotThrow(() -> EmployeeRules.validateEmploymentDates(null, HIRED, null, null));
        assertDoesNotThrow(() -> EmployeeRules.validateEmploymentDates(LocalDate.of(2020, 1, 1), null, null, null));
    }
}

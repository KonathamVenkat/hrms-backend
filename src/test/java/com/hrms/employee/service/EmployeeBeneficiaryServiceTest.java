package com.hrms.employee.service;

import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.dto.request.BeneficiariesRequest;
import com.hrms.employee.dto.response.BeneficiariesResponse;
import com.hrms.employee.entity.Employee;
import com.hrms.employee.entity.EmployeeDependent;
import com.hrms.employee.entity.Relation;
import com.hrms.employee.repository.EmployeeDependentRepository;
import com.hrms.employee.repository.EmployeeRepository;
import com.hrms.employee.repository.RelationRepository;
import com.hrms.employee.service.impl.EmployeeBeneficiaryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Beneficiaries of end-of-service and death benefits (go-live list M4): chosen from the family, shares total 100%. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmployeeBeneficiaryServiceTest {

    private static final long EMP = 10L;

    @Mock EmployeeDependentRepository dependentRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock RelationRepository relationRepository;
    @Mock AuditTrail audit;

    EmployeeBeneficiaryServiceImpl service;

    EmployeeDependent wife;
    EmployeeDependent son;
    EmployeeDependent removed;
    EmployeeDependent deceased;

    @BeforeEach
    void setUp() {
        service = new EmployeeBeneficiaryServiceImpl(dependentRepository, employeeRepository, relationRepository, audit);
        wife = dependant(1, true, true, null);
        son = dependant(2, true, true, null);
        removed = dependant(3, false, true, null);
        deceased = dependant(4, true, false, null);
        when(employeeRepository.findByIdForUpdate(EMP)).thenReturn(Optional.of(new Employee()));
        when(employeeRepository.existsById(EMP)).thenReturn(true);
        when(dependentRepository.findByEmployeeIdOrderByIdAsc(EMP)).thenReturn(List.of(wife, son, removed, deceased));
        when(relationRepository.findAllById(any())).thenReturn(List.of(
            Relation.builder().id(1L).relationTypeId(1L).code("WIFE").name("Wife").nameAr("زوجة").isActive(true).version(0L).build()));
    }

    private static EmployeeDependent dependant(long id, boolean active, boolean alive, String share) {
        return EmployeeDependent.builder().id(id).employeeId(EMP).relationId(1L).firstName("Person" + id)
            .isActive(active).isAlive(alive).beneficiaryShare(share == null ? null : new BigDecimal(share))
            .version(0L).build();
    }

    private static BeneficiariesRequest shares(Object... idAndPercent) {
        BeneficiariesRequest r = new BeneficiariesRequest();
        for (int i = 0; i < idAndPercent.length; i += 2) {
            r.getShares().add(new BeneficiariesRequest.Share((Long) idAndPercent[i], new BigDecimal((String) idAndPercent[i + 1])));
        }
        return r;
    }

    @Test
    void save_setsTheShares_clearsEveryoneElse_andAuditsIdsAndShares() {
        son.setBeneficiaryShare(new BigDecimal("100"));
        removed.setBeneficiaryShare(new BigDecimal("10"));

        BeneficiariesResponse r = service.save(EMP, shares(1L, "62.50", 2L, "37.50"));

        assertEquals(0, new BigDecimal("62.50").compareTo(wife.getBeneficiaryShare()));
        assertEquals(0, new BigDecimal("37.50").compareTo(son.getBeneficiaryShare()));
        assertNull(removed.getBeneficiaryShare());
        assertTrue(r.getComplete());
        assertEquals(0, new BigDecimal("100").compareTo(r.getTotalPercent()));
        verify(audit).record(eq("EMPLOYEE_BENEFICIARIES_SAVED"), eq("EMPLOYEE"), eq(EMP),
            argThat((String d) -> d.contains("1=62.50") && d.contains("2=37.50") && !d.contains("Person")));
    }

    @Test
    void save_sharesMustAddUpToExactlyOneHundred() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.save(EMP, shares(1L, "60", 2L, "39.99")));

        assertEquals("BENEFICIARY_SHARES_TOTAL", ex.getRuleCode());
        assertNull(wife.getBeneficiaryShare(), "nothing changes when refused");
    }

    @Test
    void save_anEmptyListClearsAllBeneficiaries() {
        wife.setBeneficiaryShare(new BigDecimal("100"));

        BeneficiariesResponse r = service.save(EMP, shares());

        assertNull(wife.getBeneficiaryShare());
        assertFalse(r.getComplete());
        assertTrue(r.getBeneficiaries().isEmpty());
    }

    @Test
    void save_aDeactivatedOrDeceasedFamilyMemberCannotBeChosen() {
        assertEquals("BENEFICIARY_NOT_ELIGIBLE", assertThrows(BusinessRuleException.class,
            () -> service.save(EMP, shares(1L, "50", 3L, "50"))).getRuleCode());
        assertEquals("BENEFICIARY_NOT_ELIGIBLE", assertThrows(BusinessRuleException.class,
            () -> service.save(EMP, shares(1L, "50", 4L, "50"))).getRuleCode());
    }

    @Test
    void save_someoneOutsideThisEmployeesFamilyIsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> service.save(EMP, shares(99L, "100")));
    }

    @Test
    void save_theSamePersonTwiceIsRefused() {
        assertEquals("BENEFICIARY_DUPLICATE", assertThrows(BusinessRuleException.class,
            () -> service.save(EMP, shares(1L, "50", 1L, "50"))).getRuleCode());
    }

    @Test
    void save_locksTheEmployeeFirst_andAnUnknownEmployeeIsNotFound() {
        when(employeeRepository.findByIdForUpdate(EMP)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.save(EMP, shares(1L, "100")));
        verify(dependentRepository, never()).saveAll(any());
    }

    @Test
    void get_flagsTheSetIncompleteWhenAShareHolderWasLaterDeactivatedOrDied() {
        wife.setBeneficiaryShare(new BigDecimal("50"));
        deceased.setBeneficiaryShare(new BigDecimal("50"));

        BeneficiariesResponse r = service.get(EMP);

        assertFalse(r.getComplete());
        assertEquals(2, r.getBeneficiaries().size());
        assertFalse(r.getBeneficiaries().stream().filter(b -> b.getDependantId() == 4L).findFirst().orElseThrow().getEligible());
        assertEquals("Wife", r.getBeneficiaries().get(0).getRelationName());
    }
}

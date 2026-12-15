package com.hrms.employee.service;

import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BadRequestException;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.dto.request.EmployeeEmergencyContactRequest;
import com.hrms.employee.dto.response.EmployeeEmergencyContactResponse;
import com.hrms.employee.entity.Employee;
import com.hrms.employee.entity.EmployeeEmergencyContact;
import com.hrms.employee.entity.Relation;
import com.hrms.employee.repository.EmployeeEmergencyContactRepository;
import com.hrms.employee.repository.EmployeeRepository;
import com.hrms.employee.repository.RelationRepository;
import com.hrms.employee.service.impl.EmployeeEmergencyContactServiceImpl;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Emergency contact persons (go-live list M3): at most two active per employee, a relation and one phone required. */
@ExtendWith(MockitoExtension.class)
class EmployeeEmergencyContactServiceTest {

    private static final long EMP = 10L;

    @Mock EmployeeEmergencyContactRepository repository;
    @Mock EmployeeRepository employeeRepository;
    @Mock RelationRepository relationRepository;
    @Mock AuditTrail audit;
    @Mock EntityManager entityManager;

    EmployeeEmergencyContactServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new EmployeeEmergencyContactServiceImpl(repository, employeeRepository, relationRepository, audit, entityManager);
    }

    private void employeeLocked() {
        when(employeeRepository.findByIdForUpdate(EMP)).thenReturn(Optional.of(new Employee()));
    }

    private static Relation relation(long id, boolean active) {
        return Relation.builder().id(id).relationTypeId(1L).code("R" + id).name("Brother").nameAr("أخ")
            .isActive(active).version(0L).build();
    }

    private static EmployeeEmergencyContact contact(long id, long employeeId, boolean active) {
        return EmployeeEmergencyContact.builder().id(id).employeeId(employeeId).relationId(1L).fullName("Deng Garang")
            .phone("0912345678").isActive(active).version(3L).build();
    }

    private static EmployeeEmergencyContactRequest request() {
        return EmployeeEmergencyContactRequest.builder().relationId(1L).fullName("  Deng Garang ")
            .phone(" 0912345678 ").altPhone("  ").version(3L).build();
    }

    @Test
    void add_trimsValues_resolvesTheRelation_andAuditsIdsOnly() {
        employeeLocked();
        when(relationRepository.findById(1L)).thenReturn(Optional.of(relation(1, true)));
        when(relationRepository.findAllById(any())).thenReturn(List.of(relation(1, true)));
        when(repository.countByEmployeeIdAndIsActiveTrue(EMP)).thenReturn(1L);
        when(repository.save(any(EmployeeEmergencyContact.class))).thenAnswer(i -> i.getArgument(0));

        EmployeeEmergencyContactResponse r = service.add(EMP, request());

        assertEquals("Deng Garang", r.getFullName());
        assertEquals("0912345678", r.getPhone());
        assertNull(r.getAltPhone());
        assertEquals("Brother", r.getRelationName());
        assertTrue(r.getIsActive());
        verify(audit).record(eq("EMPLOYEE_EMERGENCY_CONTACT_ADDED"), eq("EMPLOYEE_EMERGENCY_CONTACT"), any(),
            argThat((String d) -> !d.contains("Deng") && !d.contains("0912")));
    }

    @Test
    void add_aThirdActiveContactIsRefused_andNothingIsSaved() {
        employeeLocked();
        when(relationRepository.findById(1L)).thenReturn(Optional.of(relation(1, true)));
        when(repository.countByEmployeeIdAndIsActiveTrue(EMP)).thenReturn(2L);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> service.add(EMP, request()));

        assertEquals("EMERGENCY_CONTACT_LIMIT", ex.getRuleCode());
        verify(repository, never()).save(any());
    }

    @Test
    void add_locksTheEmployeeSoTwoRequestsCannotBothPassTheLimit() {
        employeeLocked();
        when(relationRepository.findById(1L)).thenReturn(Optional.of(relation(1, true)));
        when(repository.countByEmployeeIdAndIsActiveTrue(EMP)).thenReturn(2L);

        assertThrows(BusinessRuleException.class, () -> service.add(EMP, request()));

        var order = inOrder(employeeRepository, repository);
        order.verify(employeeRepository).findByIdForUpdate(EMP);
        order.verify(repository).countByEmployeeIdAndIsActiveTrue(EMP);
    }

    @Test
    void add_forAnUnknownEmployeeIsNotFound() {
        when(employeeRepository.findByIdForUpdate(EMP)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.add(EMP, request()));
        verify(repository, never()).save(any());
    }

    @Test
    void add_refusesAnInactiveRelation() {
        employeeLocked();
        when(relationRepository.findById(1L)).thenReturn(Optional.of(relation(1, false)));

        assertEquals("RELATION_INACTIVE",
            assertThrows(BusinessRuleException.class, () -> service.add(EMP, request())).getRuleCode());
    }

    @Test
    void activate_isRefusedWhenTwoAreAlreadyActive_butAllowedBelowTheLimit() {
        employeeLocked();
        when(repository.findById(5L)).thenReturn(Optional.of(contact(5, EMP, false)));
        when(repository.countByEmployeeIdAndIsActiveTrue(EMP)).thenReturn(2L);

        assertEquals("EMERGENCY_CONTACT_LIMIT",
            assertThrows(BusinessRuleException.class, () -> service.activate(EMP, 5L)).getRuleCode());

        when(repository.countByEmployeeIdAndIsActiveTrue(EMP)).thenReturn(1L);
        service.activate(EMP, 5L);
        verify(repository).save(argThat(c -> c.getIsActive()));
    }

    @Test
    void activate_anActiveContactIsANoOp() {
        when(repository.findById(5L)).thenReturn(Optional.of(contact(5, EMP, true)));

        service.activate(EMP, 5L);

        verify(repository, never()).save(any());
    }

    @Test
    void update_needsTheCurrentVersion_andAnActiveRecord() {
        when(repository.findById(5L)).thenReturn(Optional.of(contact(5, EMP, true)));
        when(repository.findById(6L)).thenReturn(Optional.of(contact(6, EMP, false)));
        EmployeeEmergencyContactRequest noVersion = request();
        noVersion.setVersion(null);
        EmployeeEmergencyContactRequest stale = request();
        stale.setVersion(2L);

        assertThrows(BadRequestException.class, () -> service.update(EMP, 5L, noVersion));
        assertThrows(OptimisticLockingFailureException.class, () -> service.update(EMP, 5L, stale));
        assertEquals("RECORD_INACTIVE",
            assertThrows(BusinessRuleException.class, () -> service.update(EMP, 6L, request())).getRuleCode());
    }

    @Test
    void aContactOfAnotherEmployeeIsNotFound_forEveryWrite() {
        when(repository.findById(5L)).thenReturn(Optional.of(contact(5, 99L, true)));

        assertThrows(ResourceNotFoundException.class, () -> service.update(EMP, 5L, request()));
        assertThrows(ResourceNotFoundException.class, () -> service.deactivate(EMP, 5L));
        assertThrows(ResourceNotFoundException.class, () -> service.activate(EMP, 5L));
        verify(repository, never()).save(any());
    }

    @Test
    void getAll_listsActiveContactsFirst() {
        when(employeeRepository.existsById(EMP)).thenReturn(true);
        when(repository.findByEmployeeIdOrderByIdAsc(EMP)).thenReturn(List.of(contact(1, EMP, false), contact(2, EMP, true)));

        List<EmployeeEmergencyContactResponse> all = service.getAll(EMP);

        assertEquals(List.of(2L, 1L), all.stream().map(EmployeeEmergencyContactResponse::getId).toList());
    }
}

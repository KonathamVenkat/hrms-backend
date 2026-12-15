package com.hrms.employee.service.impl;

import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BadRequestException;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.common.util.Strings;
import com.hrms.employee.dto.request.EmployeeEmergencyContactRequest;
import com.hrms.employee.dto.response.EmployeeEmergencyContactResponse;
import com.hrms.employee.entity.EmployeeEmergencyContact;
import com.hrms.employee.entity.Relation;
import com.hrms.employee.repository.EmployeeEmergencyContactRepository;
import com.hrms.employee.repository.EmployeeRepository;
import com.hrms.employee.repository.RelationRepository;
import com.hrms.employee.service.EmployeeChecks;
import com.hrms.employee.service.EmployeeEmergencyContactService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Emergency contact persons of an employee (go-live list M3). Same rules as the family records (writers are HR_ADMIN or
 * the employee themself, version on update, deactivate instead of delete, another employee's record is a 404), plus
 * at most {@link EmployeeEmergencyContact#MAX_ACTIVE} active per employee. That limit is checked under a row lock on
 * the employee, so two requests at the same time cannot both get past it. The audit trail carries ids, never names or
 * phone numbers.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeEmergencyContactServiceImpl implements EmployeeEmergencyContactService {

    private static final String TARGET = "EMPLOYEE_EMERGENCY_CONTACT";

    private final EmployeeEmergencyContactRepository repository;
    private final EmployeeRepository employeeRepository;
    private final RelationRepository relationRepository;
    private final AuditTrail audit;
    private final EntityManager entityManager;

    @Override
    public List<EmployeeEmergencyContactResponse> getAll(Long employeeId) {
        EmployeeChecks.requireExists(employeeRepository, employeeId);
        List<EmployeeEmergencyContact> rows = repository.findByEmployeeIdOrderByIdAsc(employeeId);
        Map<Long, Relation> relations = relationsOf(rows);
        return rows.stream()
            .sorted(Comparator.comparing((EmployeeEmergencyContact c) -> !c.getIsActive())
                .thenComparing(EmployeeEmergencyContact::getId))
            .map(c -> toResponse(c, relations))
            .toList();
    }

    @Override
    @Transactional
    public EmployeeEmergencyContactResponse add(Long employeeId, EmployeeEmergencyContactRequest request) {
        lockEmployee(employeeId);
        requireActiveRelation(request.getRelationId(), null);
        requireRoomForOneMore(employeeId);
        EmployeeEmergencyContact c = EmployeeEmergencyContact.builder().employeeId(employeeId).isActive(true).build();
        apply(c, request);
        EmployeeEmergencyContact saved = repository.save(c);
        entityManager.flush();
        log.info("Emergency contact {} added for employee {}", saved.getId(), employeeId);
        audit.record("EMPLOYEE_EMERGENCY_CONTACT_ADDED", TARGET, saved.getId(), summary(saved));
        return toResponse(saved, relationsOf(List.of(saved)));
    }

    @Override
    @Transactional
    public EmployeeEmergencyContactResponse update(Long employeeId, Long id, EmployeeEmergencyContactRequest request) {
        EmployeeEmergencyContact existing = find(employeeId, id);
        if (request.getVersion() == null) throw new BadRequestException("version is required to update a record");
        Versions.requireCurrent(request.getVersion(), existing.getVersion());
        if (!existing.getIsActive()) {
            throw new BusinessRuleException("RECORD_INACTIVE", "A deactivated record cannot be edited. Activate it first.");
        }
        requireActiveRelation(request.getRelationId(), existing.getRelationId());
        apply(existing, request);
        EmployeeEmergencyContact saved = repository.save(existing);
        entityManager.flush(); // so the response carries the incremented version
        audit.record("EMPLOYEE_EMERGENCY_CONTACT_UPDATED", TARGET, id, summary(saved));
        return toResponse(saved, relationsOf(List.of(saved)));
    }

    @Override
    @Transactional
    public void deactivate(Long employeeId, Long id) {
        EmployeeEmergencyContact c = find(employeeId, id);
        if (!c.getIsActive()) return;
        c.setIsActive(false);
        repository.save(c);
        audit.record("EMPLOYEE_EMERGENCY_CONTACT_DEACTIVATED", TARGET, id, summary(c));
    }

    @Override
    @Transactional
    public void activate(Long employeeId, Long id) {
        EmployeeEmergencyContact c = find(employeeId, id);
        if (c.getIsActive()) return;
        lockEmployee(employeeId);
        requireRoomForOneMore(employeeId);
        c.setIsActive(true);
        repository.save(c);
        audit.record("EMPLOYEE_EMERGENCY_CONTACT_ACTIVATED", TARGET, id, summary(c));
    }

    // ── helpers ────────────────────────────────────────────────

    /** Serialises adds and activations for one employee until the transaction ends; 404 for an unknown employee. */
    private void lockEmployee(Long employeeId) {
        employeeRepository.findByIdForUpdate(employeeId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
    }

    private void requireRoomForOneMore(Long employeeId) {
        if (repository.countByEmployeeIdAndIsActiveTrue(employeeId) >= EmployeeEmergencyContact.MAX_ACTIVE) {
            throw new BusinessRuleException("EMERGENCY_CONTACT_LIMIT", "An employee can have at most "
                + EmployeeEmergencyContact.MAX_ACTIVE + " emergency contacts. Deactivate one first.");
        }
    }

    /** The record of THIS employee only: another employee's record is reported as not found. */
    private EmployeeEmergencyContact find(Long employeeId, Long id) {
        EmployeeEmergencyContact c = repository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Emergency contact", "id", id));
        if (!c.getEmployeeId().equals(employeeId)) throw new ResourceNotFoundException("Emergency contact", "id", id);
        return c;
    }

    /** The chosen relation must exist and be active; the one the record already holds may stay as it is. */
    private void requireActiveRelation(Long relationId, Long currentId) {
        Relation relation = relationRepository.findById(relationId)
            .orElseThrow(() -> new ResourceNotFoundException("Relation", "id", relationId));
        if (!relationId.equals(currentId) && !Boolean.TRUE.equals(relation.getIsActive())) {
            throw new BusinessRuleException("RELATION_INACTIVE", "Relation is not active.");
        }
    }

    private static void apply(EmployeeEmergencyContact c, EmployeeEmergencyContactRequest r) {
        c.setRelationId(r.getRelationId());
        c.setFullName(r.getFullName().trim());
        c.setFullNameAr(Strings.trimToNull(r.getFullNameAr()));
        c.setPhone(r.getPhone().trim());
        c.setAltPhone(Strings.trimToNull(r.getAltPhone()));
    }

    private static String summary(EmployeeEmergencyContact c) {
        return "employeeId=" + c.getEmployeeId() + ", active=" + c.getIsActive();
    }

    private Map<Long, Relation> relationsOf(List<EmployeeEmergencyContact> rows) {
        return relationRepository.findAllById(rows.stream().map(EmployeeEmergencyContact::getRelationId)
                .filter(Objects::nonNull).collect(Collectors.toSet()))
            .stream().collect(Collectors.toMap(Relation::getId, Function.identity()));
    }

    private static EmployeeEmergencyContactResponse toResponse(EmployeeEmergencyContact c, Map<Long, Relation> relations) {
        Relation r = relations.get(c.getRelationId());
        return EmployeeEmergencyContactResponse.builder()
            .id(c.getId())
            .employeeId(c.getEmployeeId())
            .relationId(c.getRelationId())
            .relationName(r == null ? null : r.getName())
            .relationNameAr(r == null ? null : r.getNameAr())
            .fullName(c.getFullName())
            .fullNameAr(c.getFullNameAr())
            .phone(c.getPhone())
            .altPhone(c.getAltPhone())
            .isActive(c.getIsActive())
            .version(c.getVersion())
            .build();
    }
}

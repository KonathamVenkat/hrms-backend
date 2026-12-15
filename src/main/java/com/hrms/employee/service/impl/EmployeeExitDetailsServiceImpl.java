package com.hrms.employee.service.impl;

import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BadRequestException;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.common.util.Strings;
import com.hrms.employee.dto.request.ExitDetailsRequest;
import com.hrms.employee.dto.response.ExitDetailsResponse;
import com.hrms.employee.entity.Employee;
import com.hrms.employee.enums.ClearanceStatus;
import com.hrms.employee.repository.EmployeeRepository;
import com.hrms.employee.service.EmployeeExitDetailsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Exit details (go-live list M5). Works on deactivated employees too, since exit paperwork often follows the
 * deactivation. The save needs the employee's current version (optimistic lock). The audit names the changed fields,
 * never the reason text.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeExitDetailsServiceImpl implements EmployeeExitDetailsService {

    private final EmployeeRepository employeeRepository;
    private final AuditTrail audit;

    @Override
    public ExitDetailsResponse get(Long employeeId) {
        return toResponse(employeeId, find(employeeId));
    }

    @Override
    @Transactional
    public ExitDetailsResponse save(Long employeeId, ExitDetailsRequest r) {
        Employee e = find(employeeId);
        if (r.getVersion() == null) throw new BadRequestException("version is required to update a record");
        Versions.requireCurrent(r.getVersion(), e.getVersion());
        validateDates(e.getHireDate(), r.getLastWorkingDate(), r.getExitDate());

        String reason = Strings.trimToNull(r.getExitReason());
        ClearanceStatus clearance = r.getClearanceStatus() != null || r.getExitDate() == null
            ? r.getClearanceStatus() : ClearanceStatus.PENDING;
        List<String> changed = new ArrayList<>();
        if (!Objects.equals(e.getLastWorkingDate(), r.getLastWorkingDate())) changed.add("lastWorkingDate");
        if (!Objects.equals(e.getExitDate(), r.getExitDate())) changed.add("exitDate");
        if (!Objects.equals(e.getExitReason(), reason)) changed.add("exitReason");
        if (e.getClearanceStatus() != clearance) changed.add("clearanceStatus " + e.getClearanceStatus() + " -> " + clearance);
        if (!Objects.equals(e.getEligibleForRehire(), r.getEligibleForRehire())) changed.add("eligibleForRehire");

        e.setLastWorkingDate(r.getLastWorkingDate());
        e.setExitDate(r.getExitDate());
        e.setExitReason(reason);
        e.setClearanceStatus(clearance);
        e.setEligibleForRehire(r.getEligibleForRehire());
        Employee saved = employeeRepository.saveAndFlush(e);
        audit.record("EMPLOYEE_EXIT_DETAILS_SAVED", "EMPLOYEE", employeeId,
            changed.isEmpty() ? "no change" : "changed: " + String.join(", ", changed));
        return toResponse(employeeId, saved);
    }

    private Employee find(Long employeeId) {
        return employeeRepository.findById(employeeId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
    }

    private static void validateDates(LocalDate hired, LocalDate lastDay, LocalDate exitDate) {
        if (hired != null && ((lastDay != null && lastDay.isBefore(hired)) || (exitDate != null && exitDate.isBefore(hired)))) {
            throw new BusinessRuleException("EXIT_BEFORE_HIRE", "The exit dates cannot be before the hire date.");
        }
        if (lastDay != null && exitDate != null && lastDay.isAfter(exitDate)) {
            throw new BusinessRuleException("EXIT_DATES_ORDER", "The last working day cannot be after the exit date.");
        }
    }

    private static ExitDetailsResponse toResponse(Long employeeId, Employee e) {
        return ExitDetailsResponse.builder()
            .employeeId(employeeId)
            .lastWorkingDate(e.getLastWorkingDate())
            .exitDate(e.getExitDate())
            .exitReason(e.getExitReason())
            .clearanceStatus(e.getClearanceStatus())
            .eligibleForRehire(e.getEligibleForRehire())
            .version(e.getVersion())
            .build();
    }
}

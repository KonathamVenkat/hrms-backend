package com.hrms.employee.service.impl;

import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BadRequestException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.dto.request.EmploymentPolicyRequest;
import com.hrms.employee.dto.response.EmploymentPolicyResponse;
import com.hrms.employee.entity.EmploymentPolicy;
import com.hrms.employee.repository.EmploymentPolicyRepository;
import com.hrms.employee.service.EmploymentPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Employment policy (go-live list M6). One row, inserted by V36; until it exists the default retirement age applies.
 * A leap-day birthday retires on 28 February in a common year ({@link LocalDate#plusYears}).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmploymentPolicyServiceImpl implements EmploymentPolicyService {

    private final EmploymentPolicyRepository repository;
    private final AuditTrail audit;

    @Override
    public EmploymentPolicyResponse get() {
        return repository.findById(EmploymentPolicy.SINGLE_ROW_ID)
            .map(p -> EmploymentPolicyResponse.builder().retirementAge(p.getRetirementAge()).version(p.getVersion()).build())
            .orElseGet(() -> EmploymentPolicyResponse.builder().retirementAge(EmploymentPolicy.DEFAULT_RETIREMENT_AGE).build());
    }

    @Override
    @Transactional
    public EmploymentPolicyResponse update(EmploymentPolicyRequest request) {
        EmploymentPolicy p = repository.findById(EmploymentPolicy.SINGLE_ROW_ID)
            .orElseThrow(() -> new ResourceNotFoundException("Employment policy", "id", EmploymentPolicy.SINGLE_ROW_ID));
        if (request.getVersion() == null) throw new BadRequestException("version is required to update a record");
        Versions.requireCurrent(request.getVersion(), p.getVersion());
        int before = p.getRetirementAge();
        p.setRetirementAge(request.getRetirementAge());
        EmploymentPolicy saved = repository.saveAndFlush(p);
        audit.record("EMPLOYMENT_POLICY_UPDATED", "EMPLOYMENT_POLICY", EmploymentPolicy.SINGLE_ROW_ID,
            "retirementAge " + before + " -> " + saved.getRetirementAge());
        return EmploymentPolicyResponse.builder().retirementAge(saved.getRetirementAge()).version(saved.getVersion()).build();
    }

    @Override
    public LocalDate retirementDateOf(LocalDate dateOfBirth) {
        return dateOfBirth == null ? null : dateOfBirth.plusYears(get().getRetirementAge());
    }
}

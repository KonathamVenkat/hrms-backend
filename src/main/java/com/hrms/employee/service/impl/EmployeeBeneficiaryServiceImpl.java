package com.hrms.employee.service.impl;

import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.dto.request.BeneficiariesRequest;
import com.hrms.employee.dto.response.BeneficiariesResponse;
import com.hrms.employee.entity.EmployeeDependent;
import com.hrms.employee.entity.Relation;
import com.hrms.employee.repository.EmployeeDependentRepository;
import com.hrms.employee.repository.EmployeeRepository;
import com.hrms.employee.repository.RelationRepository;
import com.hrms.employee.service.EmployeeBeneficiaryService;
import com.hrms.employee.service.EmployeeChecks;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Beneficiaries (go-live list M4). The share lives on the family record ({@code EMPLOYEE_DEPENDENTS.BENEFICIARY_SHARE}).
 * A save replaces the whole set under a row lock on the employee, so two HR users cannot each leave half a set. A
 * share is never removed behind HR's back: when a share holder is later deactivated or marked deceased, the set is
 * reported as incomplete instead. The audit trail carries ids and percentages, never names.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeBeneficiaryServiceImpl implements EmployeeBeneficiaryService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final EmployeeDependentRepository dependentRepository;
    private final EmployeeRepository employeeRepository;
    private final RelationRepository relationRepository;
    private final AuditTrail audit;

    @Override
    public BeneficiariesResponse get(Long employeeId) {
        EmployeeChecks.requireExists(employeeRepository, employeeId);
        return toResponse(dependentRepository.findByEmployeeIdOrderByIdAsc(employeeId));
    }

    @Override
    @Transactional
    public BeneficiariesResponse save(Long employeeId, BeneficiariesRequest request) {
        employeeRepository.findByIdForUpdate(employeeId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
        List<EmployeeDependent> family = dependentRepository.findByEmployeeIdOrderByIdAsc(employeeId);
        Map<Long, BigDecimal> shares = validated(request.getShares(), family);

        for (EmployeeDependent d : family) {
            d.setBeneficiaryShare(shares.get(d.getId()));
        }
        dependentRepository.saveAll(family);
        audit.record("EMPLOYEE_BENEFICIARIES_SAVED", "EMPLOYEE", employeeId, shares.entrySet().stream()
            .map(e -> e.getKey() + "=" + e.getValue().toPlainString())
            .collect(Collectors.joining(", ", "shares: ", "")));
        return toResponse(family);
    }

    /** Each chosen person is an active, living family member of this employee, once; the shares total exactly 100. */
    private static Map<Long, BigDecimal> validated(List<BeneficiariesRequest.Share> requested, List<EmployeeDependent> family) {
        Map<Long, EmployeeDependent> byId = family.stream().collect(Collectors.toMap(EmployeeDependent::getId, Function.identity()));
        Map<Long, BigDecimal> shares = new HashMap<>();
        Set<Long> seen = new HashSet<>();
        for (BeneficiariesRequest.Share s : requested) {
            EmployeeDependent d = byId.get(s.getDependantId());
            if (d == null) throw new ResourceNotFoundException("Dependant", "id", s.getDependantId());
            if (!seen.add(d.getId())) {
                throw new BusinessRuleException("BENEFICIARY_DUPLICATE", "The same family member is listed twice.");
            }
            if (!eligible(d)) {
                throw new BusinessRuleException("BENEFICIARY_NOT_ELIGIBLE",
                    "Only an active, living family member can be a beneficiary.");
            }
            shares.put(d.getId(), s.getSharePercent());
        }
        BigDecimal total = shares.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (!shares.isEmpty() && total.compareTo(HUNDRED) != 0) {
            throw new BusinessRuleException("BENEFICIARY_SHARES_TOTAL",
                "The shares must add up to exactly 100%. They add up to " + total.toPlainString() + "%.");
        }
        return shares;
    }

    private static boolean eligible(EmployeeDependent d) {
        return Boolean.TRUE.equals(d.getIsActive()) && Boolean.TRUE.equals(d.getIsAlive());
    }

    private BeneficiariesResponse toResponse(List<EmployeeDependent> family) {
        List<EmployeeDependent> holders = family.stream().filter(d -> d.getBeneficiaryShare() != null).toList();
        Map<Long, Relation> relations = relationRepository.findAllById(holders.stream().map(EmployeeDependent::getRelationId)
                .filter(Objects::nonNull).collect(Collectors.toSet()))
            .stream().collect(Collectors.toMap(Relation::getId, Function.identity()));
        BigDecimal total = holders.stream().map(EmployeeDependent::getBeneficiaryShare).reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean allEligible = holders.stream().allMatch(EmployeeBeneficiaryServiceImpl::eligible);
        return BeneficiariesResponse.builder()
            .beneficiaries(holders.stream().map(d -> {
                Relation r = relations.get(d.getRelationId());
                return BeneficiariesResponse.Beneficiary.builder()
                    .dependantId(d.getId())
                    .firstName(d.getFirstName())
                    .middleName(d.getMiddleName())
                    .lastName(d.getLastName())
                    .fourthName(d.getFourthName())
                    .relationName(r == null ? null : r.getName())
                    .relationNameAr(r == null ? null : r.getNameAr())
                    .sharePercent(d.getBeneficiaryShare())
                    .eligible(eligible(d))
                    .build();
            }).toList())
            .totalPercent(total)
            .complete(!holders.isEmpty() && allEligible && total.compareTo(HUNDRED) == 0)
            .build();
    }
}

package com.hrms.employee.service.impl;

import com.hrms.employee.dto.response.ExpiringDocumentResponse;
import com.hrms.employee.repository.ExpiringDocumentRepository;
import com.hrms.employee.repository.projection.ExpiringDocumentProjection;
import com.hrms.employee.service.ExpiringDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** "Expiring soon" for the HR dashboard (go-live list M7). Today is the business time zone's date (BusinessTimeZone). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExpiringDocumentServiceImpl implements ExpiringDocumentService {

    private final ExpiringDocumentRepository repository;

    @Override
    public Page<ExpiringDocumentResponse> list(Pageable pageable) {
        LocalDate today = LocalDate.now();
        return repository.findExpiringBy(today.plusDays(WARNING_DAYS), pageable).map(p -> toResponse(p, today));
    }

    private static ExpiringDocumentResponse toResponse(ExpiringDocumentProjection p, LocalDate today) {
        LocalDate expires = LocalDate.parse(p.getExpiryDate());
        return ExpiringDocumentResponse.builder()
            .employeeId(p.getEmployeeId())
            .employeeCode(p.getEmployeeCode())
            .employeeName(Stream.of(p.getFirstName(), p.getLastName())
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" ")))
            .documentType(p.getDocumentType())
            .expiryDate(expires)
            .daysLeft(ChronoUnit.DAYS.between(today, expires))
            .expired(expires.isBefore(today))
            .build();
    }
}

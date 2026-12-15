package com.hrms.employee.repository;

import com.hrms.employee.entity.EmployeeEmergencyContact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmployeeEmergencyContactRepository extends JpaRepository<EmployeeEmergencyContact, Long> {
    List<EmployeeEmergencyContact> findByEmployeeIdOrderByIdAsc(Long employeeId);

    long countByEmployeeIdAndIsActiveTrue(Long employeeId);
}

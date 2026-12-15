package com.hrms.employee.repository;

import com.hrms.employee.entity.EmploymentPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EmploymentPolicyRepository extends JpaRepository<EmploymentPolicy, Long> {
}

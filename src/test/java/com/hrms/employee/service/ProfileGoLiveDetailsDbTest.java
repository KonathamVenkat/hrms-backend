package com.hrms.employee.service;

import com.hrms.common.enums.EmploymentType;
import com.hrms.common.enums.Gender;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.employee.DatabaseTest;
import com.hrms.employee.dto.request.BeneficiariesRequest;
import com.hrms.employee.dto.request.EmployeeDependentRequest;
import com.hrms.employee.dto.request.EmployeeEmergencyContactRequest;
import com.hrms.employee.dto.request.ExitDetailsRequest;
import com.hrms.employee.dto.request.RelationRequest;
import com.hrms.employee.dto.request.RelationTypeRequest;
import com.hrms.employee.dto.response.ExpiringDocumentResponse;
import com.hrms.employee.entity.Employee;
import com.hrms.employee.entity.EmployeeIdentityInfo;
import com.hrms.employee.enums.ClearanceStatus;
import com.hrms.employee.repository.EmployeeIdentityInfoRepository;
import com.hrms.employee.repository.EmployeeRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The go-live profile details M2-M7 against a real Oracle with V36 applied: column names and types (Hibernate's
 * validate at startup plus a real write and read-back) and the native "expiring soon" query.
 */
@Transactional
class ProfileGoLiveDetailsDbTest extends DatabaseTest {

    @Autowired EmployeeRepository employeeRepository;
    @Autowired EmployeeIdentityInfoRepository identityRepository;
    @Autowired EmployeeEmergencyContactService emergencyContacts;
    @Autowired EmployeeDependentService dependants;
    @Autowired EmployeeBeneficiaryService beneficiaries;
    @Autowired EmployeeExitDetailsService exitDetails;
    @Autowired EmploymentPolicyService employmentPolicy;
    @Autowired ExpiringDocumentService expiringDocuments;
    @Autowired RelationTypeService relationTypes;
    @Autowired RelationService relations;
    @PersistenceContext EntityManager em;

    private void fresh() {
        em.flush();
        em.clear();
    }

    private Employee employee(String tag, boolean active) {
        Employee e = employeeRepository.saveAndFlush(Employee.builder()
            .firstName("Golive").firstNameAr("ع").lastName("Tester" + tag).lastNameAr("ل")
            .dateOfBirth(LocalDate.of(1990, 7, 4)).gender(Gender.MALE)
            .personalEmail("golive-p-" + tag + "@example.test").workEmail("golive-w-" + tag + "@example.test")
            .hireDate(LocalDate.of(2024, 1, 15)).employmentType(EmploymentType.FULL_TIME).isActive(active).build());
        fresh();
        return e;
    }

    private Long relation(String code) {
        Long typeId = relationTypes.create(RelationTypeRequest.builder().code("GL_" + code).name("Family").nameAr("أسرة").build()).getId();
        fresh();
        Long id = relations.create(RelationRequest.builder().relationTypeId(typeId).code("GL_R_" + code).name("Brother").nameAr("أخ").build()).getId();
        fresh();
        return id;
    }

    private void identity(Long employeeId, LocalDate nationalIdExpiry, LocalDate passportExpiry) {
        identityRepository.saveAndFlush(EmployeeIdentityInfo.builder().employeeId(employeeId)
            .nationalId("GL" + employeeId).passportNumber("GLP" + employeeId)
            .nationalIdExpiryDate(nationalIdExpiry).passportExpiryDate(passportExpiry).build());
        fresh();
    }

    @Test
    void m2_theNationalIdExpiryIsStoredAndReadBack() {
        Long emp = employee("m2", true).getId();
        identity(emp, LocalDate.of(2031, 5, 31), null);

        assertEquals(LocalDate.of(2031, 5, 31), identityRepository.findByEmployeeId(emp).orElseThrow().getNationalIdExpiryDate());
    }

    @Test
    void m3_twoEmergencyContactsAreStored_withArabic_andAThirdIsRefused() {
        Long emp = employee("m3", true).getId();
        Long rel = relation("M3");
        for (int i = 1; i <= 2; i++) {
            emergencyContacts.add(emp, EmployeeEmergencyContactRequest.builder().relationId(rel)
                .fullName("Contact " + i).fullNameAr("جهة " + i).phone("+211 91200000" + i).build());
            fresh();
        }

        assertEquals(List.of("جهة 1", "جهة 2"), emergencyContacts.getAll(emp).stream().map(c -> c.getFullNameAr()).toList());
        assertEquals("EMERGENCY_CONTACT_LIMIT", assertThrows(BusinessRuleException.class, () -> emergencyContacts.add(emp,
            EmployeeEmergencyContactRequest.builder().relationId(rel).fullName("Third").phone("0912").build())).getRuleCode());
    }

    @Test
    void m4_beneficiarySharesAreStoredWithTwoDecimals() {
        Long emp = employee("m4", true).getId();
        Long rel = relation("M4");
        Long a = dependants.add(emp, EmployeeDependentRequest.builder().relationId(rel).firstName("A").build()).getId();
        Long b = dependants.add(emp, EmployeeDependentRequest.builder().relationId(rel).firstName("B").build()).getId();
        fresh();

        BeneficiariesRequest req = new BeneficiariesRequest();
        req.getShares().add(new BeneficiariesRequest.Share(a, new BigDecimal("33.34")));
        req.getShares().add(new BeneficiariesRequest.Share(b, new BigDecimal("66.66")));
        beneficiaries.save(emp, req);
        fresh();

        var read = beneficiaries.get(emp);
        assertTrue(read.getComplete());
        assertEquals(0, new BigDecimal("33.34").compareTo(read.getBeneficiaries().get(0).getSharePercent()));
    }

    @Test
    void m5_exitDetailsAreStoredOnADeactivatedEmployee() {
        Employee e = employee("m5", false);
        ExitDetailsRequest req = new ExitDetailsRequest();
        req.setExitDate(LocalDate.of(2026, 11, 30));
        req.setExitReason("انتقل إلى الخارج");
        req.setEligibleForRehire(false);
        req.setVersion(e.getVersion());

        exitDetails.save(e.getId(), req);
        fresh();

        var read = exitDetails.get(e.getId());
        assertEquals(ClearanceStatus.PENDING, read.getClearanceStatus());
        assertEquals("انتقل إلى الخارج", read.getExitReason());
        assertFalse(read.getEligibleForRehire());
    }

    @Test
    void m6_v36InsertsTheDefaultRetirementAgeOfSixty() {
        assertEquals(60, employmentPolicy.get().getRetirementAge());
        assertNotNull(employmentPolicy.get().getVersion(), "the row exists, so HR_ADMIN can change it");
        assertEquals(LocalDate.of(2050, 7, 4), employmentPolicy.retirementDateOf(LocalDate.of(1990, 7, 4)));
    }

    @Test
    void m7_listsDocumentsWithinSixtyDaysAndExpiredOnes_soonestFirst_forActiveEmployeesOnly() {
        LocalDate today = LocalDate.now();
        Long soon = employee("m7a", true).getId();
        identity(soon, today.plusDays(30), today.minusDays(5));   // national ID soon, passport expired
        Long later = employee("m7b", true).getId();
        identity(later, today.plusDays(61), null);                  // outside the window
        Long gone = employee("m7c", false).getId();
        identity(gone, today.plusDays(1), null);                    // inactive employee

        List<ExpiringDocumentResponse> rows = expiringDocuments.list(PageRequest.of(0, 100)).getContent().stream()
            .filter(r -> List.of(soon, later, gone).contains(r.getEmployeeId())).toList();

        assertEquals(List.of("PASSPORT", "NATIONAL_ID"), rows.stream().map(ExpiringDocumentResponse::getDocumentType).toList());
        assertTrue(rows.get(0).getExpired());
        assertEquals(-5L, rows.get(0).getDaysLeft());
        assertEquals(30L, rows.get(1).getDaysLeft());
        assertEquals("Golive Testerm7a", rows.get(1).getEmployeeName());
    }
}

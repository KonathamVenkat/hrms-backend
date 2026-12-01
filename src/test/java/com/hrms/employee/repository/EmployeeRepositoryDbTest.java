package com.hrms.employee.repository;

import com.hrms.employee.DatabaseTest;
import com.hrms.common.enums.EmploymentType;
import com.hrms.common.enums.Gender;
import com.hrms.employee.entity.Employee;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** The native and bulk queries in EmployeeRepository, run against a real Oracle database. */
@Transactional
class EmployeeRepositoryDbTest extends DatabaseTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired EmployeeRepository repo;
    @PersistenceContext EntityManager em;

    @Test
    void detailQueryReturnsTheEmployeeWithItsDatabaseAssignedCode() {
        Employee e = employee("Amira", "Nasser");

        var detail = repo.findDetailById(e.getId()).orElseThrow();

        assertEquals("Amira", detail.getFirstName());
        assertEquals(e.getEmployeeCode(), detail.getEmployeeCode());
        assertNotNull(detail.getEmployeeCode(), "the database trigger assigns the code");
        assertEquals(LocalDate.of(2024, 1, 15).toString(), detail.getHireDate());
        assertTrue(repo.findDetailById(-1L).isEmpty());
    }

    @Test
    void searchFindsByNameAndFiltersByStatusAndActiveFlag() {
        Employee e = employee("Zuberi", "Quartermain");
        var any = PageRequest.of(0, 10);

        var byName = repo.findAllWithFilters("quartermain", null, null, null, null, 1, any);
        assertEquals(1, byName.getTotalElements());
        assertEquals(e.getId(), byName.getContent().get(0).getEmployeeId());

        assertEquals(0, repo.findAllWithFilters("quartermain", null, "TERMINATED", null, null, 1, any).getTotalElements());
        assertEquals(0, repo.findAllWithFilters("quartermain", null, null, null, null, 0, any).getTotalElements());
    }

    @Autowired NationalityRepository nationalities;
    @Autowired ReligionRepository religions;

    @Test
    void anEmployeeWithoutAPersonalEmailIsSaved_andNationalityAndReligionAreReadFromTheirMasters() {
        int n = SEQ.incrementAndGet();
        var nat = nationalities.saveAndFlush(com.hrms.employee.entity.Nationality.builder()
            .code("NAT_V34_" + n).name("Southsudanese V34 " + n).nameAr("جنوب سوداني " + n).isActive(true).build());
        var rel = religions.saveAndFlush(com.hrms.employee.entity.Religion.builder()
            .code("REL_V34_" + n).name("Religion V34 " + n).nameAr("دين " + n).isActive(true).build());
        Employee e = employee("Noemail", "Person");
        e.setPersonalEmail(null);
        e.setNationalityId(nat.getId());
        e.setReligionId(rel.getId());
        repo.saveAndFlush(e);
        em.clear();

        var detail = repo.findDetailById(e.getId()).orElseThrow();
        assertNull(detail.getPersonalEmail());
        assertEquals(nat.getId(), detail.getNationalityId());
        assertEquals("Southsudanese V34 " + n, detail.getNationality());
        assertEquals("جنوب سوداني " + n, detail.getNationalityNameAr());
        assertEquals(rel.getId(), detail.getReligionId());
        assertEquals("Religion V34 " + n, detail.getReligion());
        assertEquals("دين " + n, detail.getReligionNameAr());

        var listed = repo.findAllWithFilters("noemail person", null, null, null, null, 1, PageRequest.of(0, 10));
        assertEquals("Southsudanese V34 " + n, listed.getContent().get(0).getNationality());
    }

    @Test
    void theMappingScriptLinksTheOldTextToTheMasterWithTheSameName_andLeavesTheRestAlone() throws Exception {
        int n = SEQ.incrementAndGet();
        var nat = nationalities.saveAndFlush(com.hrms.employee.entity.Nationality.builder()
            .code("NAT_MAP_" + n).name("Mapland " + n).nameAr("خريطة " + n).isActive(true).build());
        var rel = religions.saveAndFlush(com.hrms.employee.entity.Religion.builder()
            .code("REL_MAP_" + n).name("Mapfaith " + n).nameAr("إيمان " + n).isActive(true).build());
        Employee matched = employee("Mapped", "Text");
        Employee unknown = employee("Unmapped", "Text");
        Employee kept = employee("Kept", "Id");
        kept.setNationalityId(nat.getId());
        repo.saveAndFlush(kept);
        setText(matched.getId(), "  mapland " + n + " ", "MAPFAITH " + n);
        setText(unknown.getId(), "Atlantis", null);
        setText(kept.getId(), "Atlantis", null);

        // The same statements V34 runs once, kept re-runnable in db/sync_employee_master_ids.sql for the seed scripts.
        String script = java.nio.file.Files.readString(java.nio.file.Path.of("db/sync_employee_master_ids.sql"))
            .lines().filter(l -> !l.trim().startsWith("--")).collect(java.util.stream.Collectors.joining("\n"));
        int updates = 0;
        for (String statement : script.split(";")) {
            String sql = statement.trim();
            if (sql.toUpperCase().startsWith("UPDATE")) {
                updates++;
                em.createNativeQuery(sql).executeUpdate();
            }
        }
        em.clear();

        assertEquals(2, updates, "the script fills both nationality and religion");
        assertEquals(nat.getId(), repo.findById(matched.getId()).orElseThrow().getNationalityId(), "case and spaces ignored");
        assertEquals(rel.getId(), repo.findById(matched.getId()).orElseThrow().getReligionId());
        assertNull(repo.findById(unknown.getId()).orElseThrow().getNationalityId(), "no master of that name");
        assertEquals(nat.getId(), repo.findById(kept.getId()).orElseThrow().getNationalityId(), "an id already set is kept");
    }

    private void setText(Long id, String nationality, String religion) {
        em.createNativeQuery("UPDATE HRMS.EMPLOYEES SET NATIONALITY = :n, RELIGION = :r WHERE EMPLOYEE_ID = :id")
            .setParameter("n", nationality).setParameter("r", religion).setParameter("id", id).executeUpdate();
    }

    @Test
    void manyEmployeesMayHaveNoPersonalEmail_butAGivenOneIsStillUnique() {
        Employee a = employee("NoMail", "One");
        Employee b = employee("NoMail", "Two");
        a.setPersonalEmail(null);
        b.setPersonalEmail(null);
        repo.saveAndFlush(a);
        repo.saveAndFlush(b);

        Employee c = employee("Dup", "Mail");
        c.setPersonalEmail(employee("Other", "Mail").getPersonalEmail());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> repo.saveAndFlush(c));
    }

    @Test
    void aNationalityIdThatIsNotInTheMasterIsRefusedByTheDatabase() {
        Employee e = employee("Bad", "Nationality");
        e.setNationalityId(-42L);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> repo.saveAndFlush(e));
    }

    private long hits(String keyword) {
        return repo.findAllWithFilters(keyword, null, null, null, null, 1, PageRequest.of(0, 10)).getTotalElements();
    }

    @Test
    void searchFindsTheFullName_asTypedWithOrWithoutTheMiddleName() {
        Employee e = employee("Grace", "Nyakimtest");
        e.setMiddleName("Achol");
        repo.saveAndFlush(e);

        assertEquals(1, hits("grace nyakimtest"));
        assertEquals(1, hits("Grace Achol Nyakimtest"));
        assertEquals(1, hits("achol nyakimtest"));
        assertEquals(0, hits("nyakimtest grace"), "the name in a different order is another name");
    }

    @Test
    void searchFindsTheArabicName_partOrWhole() {
        Employee e = employee("Arabic", "Searchable");
        e.setFirstNameAr("غريسة");
        e.setLastNameAr("نياكيمية");
        repo.saveAndFlush(e);

        assertEquals(1, hits("نياكيمية"));
        assertEquals(1, hits("غريسة نياكيمية"));
    }

    @Test
    void searchFindsAPhoneNumber_whateverSpacesOrDashesWereTyped() {
        Employee e = employee("Phone", "Searchable");
        e.setPersonalPhone("+211 912 777 431");
        e.setWorkPhone("0955-123-456");
        repo.saveAndFlush(e);

        assertEquals(1, hits("912777431"));
        assertEquals(1, hits("912 777 431"));
        assertEquals(1, hits("0955123456"));
        assertEquals(1, hits("955-123"));
    }

    @Test
    void searchTreatsAPercentSignLiterally() {
        employee("Percy", "Literal");
        var any = PageRequest.of(0, 10);

        // EmployeeServiceImpl escapes % as \% before calling the query; unescaped it would match everyone.
        assertEquals(0, repo.findAllWithFilters("\\%", null, null, null, null, 1, any).getTotalElements());
        assertTrue(repo.findAllWithFilters("%", null, null, null, null, 1, any).getTotalElements() >= 1);
    }

    @Test
    void deactivatingBumpsTheVersionSoAnOpenScreenIsRefused() {
        Employee e = employee("Hassan", "Versioned");
        long before = e.getVersion();

        int rows = repo.softDeleteById(e.getId(), "tester");

        assertEquals(1, rows);
        Employee reloaded = repo.findById(e.getId()).orElseThrow();
        assertFalse(reloaded.getIsActive());
        assertEquals(before + 1, reloaded.getVersion());
    }

    @Test
    void rowLockQueryWorks() {
        Employee e = employee("Lock", "Test");
        assertTrue(repo.findByIdForUpdate(e.getId()).isPresent());
    }

    /** Same shape as EmployeeServiceImpl.createEmployee: save, then refresh to read the generated code. */
    private Employee employee(String first, String last) {
        int n = SEQ.incrementAndGet();
        Employee e = repo.saveAndFlush(Employee.builder()
            .firstName(first).firstNameAr("ع" + n)
            .lastName(last).lastNameAr("ل" + n)
            .dateOfBirth(LocalDate.of(1990, 5, 1))
            .gender(Gender.FEMALE)
            .personalEmail("p" + n + "@example.test")
            .workEmail("w" + n + "@example.test")
            .hireDate(LocalDate.of(2024, 1, 15))
            .employmentType(EmploymentType.FULL_TIME)
            .build());
        em.refresh(e);
        return e;
    }
}

package com.hrms.employee.service;

import com.hrms.common.enums.EmploymentType;
import com.hrms.common.enums.Gender;
import com.hrms.employee.dto.request.CreateEmployeeRequest;
import com.hrms.employee.dto.request.UpdateEmployeeRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Field rules shared by the create and edit requests of an employee: names may not hold control or invisible
 * characters, phone numbers must look like phone numbers, and the personal e-mail is optional.
 */
class EmployeeRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> refused(Object r) {
        return validator.validate(r).stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    private CreateEmployeeRequest create() {
        return CreateEmployeeRequest.builder()
            .firstName("Grace").firstNameAr("غريس").lastName("Nyakim").lastNameAr("نياكيم")
            .dateOfBirth(LocalDate.of(1990, 1, 1)).gender(Gender.FEMALE)
            .hireDate(LocalDate.of(2026, 9, 1)).employmentType(EmploymentType.FULL_TIME)
            .username("grace.n").password("Str0ngPass1").role("EMPLOYEE")
            .build();
    }

    private UpdateEmployeeRequest update() {
        return UpdateEmployeeRequest.builder()
            .firstName("Grace").firstNameAr("غريس").lastName("Nyakim").lastNameAr("نياكيم")
            .dateOfBirth(LocalDate.of(1990, 1, 1)).gender(Gender.FEMALE)
            .hireDate(LocalDate.of(2026, 9, 1)).employmentType(EmploymentType.FULL_TIME)
            .employmentStatus(com.hrms.common.enums.EmploymentStatus.ACTIVE).version(0L)
            .build();
    }

    // ── Roles HR may give on the form ───────────────────────

    @Test
    void generalManagerAndCeoMayBeGiven_butNotSystemAdmin_onCreateAndOnEdit() {
        for (String role : new String[]{"GENERAL_MANAGER", "CEO"}) {
            CreateEmployeeRequest c = create();
            c.setRole(role);
            UpdateEmployeeRequest u = update();
            u.setRole(role);
            assertTrue(refused(c).isEmpty(), role);
            assertTrue(refused(u).isEmpty(), role);
        }
        CreateEmployeeRequest admin = create();
        admin.setRole("SYSTEM_ADMIN");
        UpdateEmployeeRequest adminEdit = update();
        adminEdit.setRole("SYSTEM_ADMIN");
        assertEquals(Set.of("role"), refused(admin));
        assertEquals(Set.of("role"), refused(adminEdit));
    }

    // ── Personal e-mail is optional ─────────────────────────

    @Test
    void anEmployeeWithoutAPersonalEmailIsAccepted_onCreateAndOnEdit() {
        assertTrue(refused(create()).isEmpty(), refused(create()).toString());
        assertTrue(refused(update()).isEmpty(), refused(update()).toString());
    }

    @Test
    void aPersonalEmailThatIsGivenMustStillBeAnEmail() {
        CreateEmployeeRequest c = create();
        c.setPersonalEmail("not-an-email");
        UpdateEmployeeRequest u = update();
        u.setPersonalEmail("not-an-email");
        assertEquals(Set.of("personalEmail"), refused(c));
        assertEquals(Set.of("personalEmail"), refused(u));
    }

    // ── Names ───────────────────────────────────────────────

    private void eachNameIsChecked(String bad) {
        BiConsumer<String, BiConsumer<CreateEmployeeRequest, String>> onCreate = (field, set) -> {
            CreateEmployeeRequest c = create();
            set.accept(c, bad);
            assertEquals(Set.of(field), refused(c), field + " on create");
        };
        onCreate.accept("firstName", CreateEmployeeRequest::setFirstName);
        onCreate.accept("middleName", CreateEmployeeRequest::setMiddleName);
        onCreate.accept("lastName", CreateEmployeeRequest::setLastName);
        onCreate.accept("firstNameAr", CreateEmployeeRequest::setFirstNameAr);
        onCreate.accept("middleNameAr", CreateEmployeeRequest::setMiddleNameAr);
        onCreate.accept("lastNameAr", CreateEmployeeRequest::setLastNameAr);

        BiConsumer<String, BiConsumer<UpdateEmployeeRequest, String>> onEdit = (field, set) -> {
            UpdateEmployeeRequest u = update();
            set.accept(u, bad);
            assertEquals(Set.of(field), refused(u), field + " on edit");
        };
        onEdit.accept("firstName", UpdateEmployeeRequest::setFirstName);
        onEdit.accept("middleName", UpdateEmployeeRequest::setMiddleName);
        onEdit.accept("lastName", UpdateEmployeeRequest::setLastName);
        onEdit.accept("firstNameAr", UpdateEmployeeRequest::setFirstNameAr);
        onEdit.accept("middleNameAr", UpdateEmployeeRequest::setMiddleNameAr);
        onEdit.accept("lastNameAr", UpdateEmployeeRequest::setLastNameAr);
    }

    @Test
    void namesWithAnInvisibleCharacterAreRefused() {
        eachNameIsChecked("Gra​ce");   // zero-width space
        eachNameIsChecked("Grace‮");  // right-to-left override
    }

    @Test
    void namesWithAControlCharacterAreRefused() {
        eachNameIsChecked("Gra\u0007ce");
        eachNameIsChecked("Grace\nNyakim");
    }

    @Test
    void ordinaryNamesInEitherAlphabet_withSpacesHyphensAndApostrophes_areAccepted() {
        CreateEmployeeRequest c = create();
        c.setFirstName("Mary-Anne");
        c.setMiddleName("O'Neil");
        c.setLastName("Deng Garang");
        c.setMiddleNameAr("عبد الله");
        assertTrue(refused(c).isEmpty(), refused(c).toString());
    }

    // ── Phones ──────────────────────────────────────────────

    @Test
    void usualPhoneNumberShapesAreAccepted() {
        for (String phone : new String[] {"+211 912 345 678", "0912345678", "(0)912-345-678", "+211912345678"}) {
            CreateEmployeeRequest c = create();
            c.setPersonalPhone(phone);
            c.setWorkPhone(phone);
            assertTrue(refused(c).isEmpty(), phone + " " + refused(c));
            UpdateEmployeeRequest u = update();
            u.setPersonalPhone(phone);
            u.setWorkPhone(phone);
            assertTrue(refused(u).isEmpty(), phone + " " + refused(u));
        }
    }

    @Test
    void textOrTooFewOrTooManyDigitsAreRefused() {
        for (String phone : new String[] {"call me", "12345", "+211 912<b>", "1234567890123456", "++211912345678"}) {
            CreateEmployeeRequest c = create();
            c.setPersonalPhone(phone);
            c.setWorkPhone(phone);
            assertEquals(Set.of("personalPhone", "workPhone"), refused(c), phone);
            UpdateEmployeeRequest u = update();
            u.setPersonalPhone(phone);
            u.setWorkPhone(phone);
            assertEquals(Set.of("personalPhone", "workPhone"), refused(u), phone);
        }
    }

    @Test
    void theSearchTextIsCappedAtOneHundredCharacters() {
        var ok = com.hrms.employee.dto.request.EmployeeFilterRequest.builder().keyword("a".repeat(100)).build();
        var tooLong = com.hrms.employee.dto.request.EmployeeFilterRequest.builder().keyword("a".repeat(101)).build();
        assertTrue(refused(ok).isEmpty());
        assertEquals(Set.of("keyword"), refused(tooLong));
    }

    @Test
    void anEmptyPhoneMeansNoPhone() {
        CreateEmployeeRequest c = create();
        c.setPersonalPhone("");
        assertTrue(refused(c).isEmpty(), refused(c).toString());
    }
}

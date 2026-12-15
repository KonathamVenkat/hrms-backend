package com.hrms.employee.controller;

import com.hrms.auth.security.EmployeeAccessGuard;
import com.hrms.common.exception.GlobalExceptionHandler;
import com.hrms.employee.service.EducationLevelService;
import com.hrms.employee.service.ProfessionService;
import com.hrms.employee.service.EmployeeDependentService;
import com.hrms.employee.service.EmployeeEducationService;
import com.hrms.employee.service.EmployeeBeneficiaryService;
import com.hrms.employee.service.EmployeeEmergencyContactService;
import com.hrms.employee.service.EmployeeExperienceService;
import com.hrms.employee.service.EmployeeLanguageService;
import com.hrms.employee.service.EmployeeReferenceService;
import com.hrms.employee.service.EmployeeTrainingService;
import com.hrms.employee.service.LanguageLevelService;
import com.hrms.employee.service.LanguageService;
import com.hrms.employee.service.CityService;
import com.hrms.employee.service.NationalityService;
import com.hrms.employee.service.ProvinceService;
import com.hrms.employee.service.RelationService;
import com.hrms.employee.service.ReligionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Who may touch the six employee-information tabs: anyone signed in may read (the guard then limits an employee to
 * their own record), HR_ADMIN or the employee themself (the guard) may add, change, deactivate or activate, and HR_ADMIN and employees may use the dropdowns.
 * The JWT filter chain is not part of this test (same setup as EmployeeBankAccountSecurityTest).
 */
@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = EmployeeInfoControllersSecurityTest.TestConfig.class)
class EmployeeInfoControllersSecurityTest {

    // Not annotated @Configuration on purpose, see EmployeeEndpointSecurityTest.
    @EnableWebMvc
    @EnableMethodSecurity
    static class TestConfig {
        @Bean GlobalExceptionHandler globalExceptionHandler() { return new GlobalExceptionHandler(); }
        @Bean("employeeAccessGuard") EmployeeAccessGuard accessGuard() { return mock(EmployeeAccessGuard.class); }
        @Bean EmployeeDependentService dependants() { return mock(EmployeeDependentService.class); }
        @Bean EmployeeEducationService education() { return mock(EmployeeEducationService.class); }
        @Bean EmployeeTrainingService training() { return mock(EmployeeTrainingService.class); }
        @Bean EmployeeLanguageService languages() { return mock(EmployeeLanguageService.class); }
        @Bean EmployeeExperienceService experience() { return mock(EmployeeExperienceService.class); }
        @Bean EmployeeReferenceService references() { return mock(EmployeeReferenceService.class); }
        @Bean EmployeeEmergencyContactService emergencyContacts() { return mock(EmployeeEmergencyContactService.class); }
        @Bean EmployeeDependentController c1(EmployeeDependentService s, EmployeeAccessGuard g) { return new EmployeeDependentController(s, g); }
        @Bean EmployeeEducationController c2(EmployeeEducationService s, EmployeeAccessGuard g) { return new EmployeeEducationController(s, g); }
        @Bean EmployeeTrainingController c3(EmployeeTrainingService s, EmployeeAccessGuard g) { return new EmployeeTrainingController(s, g); }
        @Bean EmployeeLanguageController c4(EmployeeLanguageService s, EmployeeAccessGuard g) { return new EmployeeLanguageController(s, g); }
        @Bean EmployeeExperienceController c5(EmployeeExperienceService s, EmployeeAccessGuard g) { return new EmployeeExperienceController(s, g); }
        @Bean EmployeeReferenceController c6(EmployeeReferenceService s, EmployeeAccessGuard g) { return new EmployeeReferenceController(s, g); }
        @Bean EmployeeEmergencyContactController c7(EmployeeEmergencyContactService s, EmployeeAccessGuard g) { return new EmployeeEmergencyContactController(s, g); }
        @Bean EmployeeBeneficiaryService beneficiaries() { return mock(EmployeeBeneficiaryService.class); }
        @Bean EmployeeBeneficiaryController c8(EmployeeBeneficiaryService s, EmployeeAccessGuard g) { return new EmployeeBeneficiaryController(s, g); }
        @Bean ReferenceLookupController lookups() {
            return new ReferenceLookupController(mock(NationalityService.class), mock(ReligionService.class),
                mock(ProvinceService.class), mock(CityService.class), mock(RelationService.class),
                mock(LanguageService.class), mock(LanguageLevelService.class), mock(EducationLevelService.class),
                mock(ProfessionService.class), mock(com.hrms.employee.service.SpecializationService.class),
                mock(com.hrms.employee.service.ContractTypeService.class));
        }
    }

    static Stream<String> sections() {
        return Stream.of("dependants", "education", "training", "languages", "experience", "references",
            "emergency-contacts");
    }

    /** One body that satisfies every section's required fields. */
    private static final String BODY = "{\"relationId\":1,\"firstName\":\"A\",\"qualification\":\"q\",\"courseName\":\"c\","
        + "\"languageId\":1,\"employerName\":\"e\",\"fullName\":\"F\",\"phone\":\"0912345678\",\"version\":0}";

    @Autowired WebApplicationContext context;
    @Autowired EmployeeAccessGuard accessGuard;
    @Autowired EmployeeDependentService dependants;
    @Autowired EmployeeBeneficiaryService beneficiaries;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(accessGuard, dependants, beneficiaries);
        when(accessGuard.isSelfOrAdmin(anyLong())).thenReturn(true); // a caller on their own record, or HR_ADMIN
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private static String base(String section) {
        return "/api/v1/employees/10/" + section;
    }

    /** Every writing verb: a refused caller gets 403, an allowed one gets 200 (201 on add). */
    private void writes(String section, int expected) throws Exception {
        mvc.perform(post(base(section)).contentType("application/json").content(BODY))
            .andExpect(status().is(expected == 200 ? 201 : expected));
        mvc.perform(put(base(section) + "/1").contentType("application/json").content(BODY)).andExpect(status().is(expected));
        mvc.perform(patch(base(section) + "/1/deactivate")).andExpect(status().is(expected));
        mvc.perform(patch(base(section) + "/1/activate")).andExpect(status().is(expected));
    }

    @ParameterizedTest
    @MethodSource("sections")
    @WithMockUser(roles = "HR_ADMIN")
    void hrAdminMayReadAndChange(String section) throws Exception {
        writes(section, 200);
        mvc.perform(get(base(section))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @MethodSource("sections")
    @WithMockUser(roles = "HR_MANAGER")
    void hrManagerMayReadButNotChangeAnotherEmployeesRecord(String section) throws Exception {
        when(accessGuard.isSelfOrAdmin(anyLong())).thenReturn(false);
        writes(section, 403);
        mvc.perform(get(base(section))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @MethodSource("sections")
    @WithMockUser(roles = "EMPLOYEE")
    void employeeChangesAndReadsOnlyTheirOwn(String section) throws Exception {
        writes(section, 200); // the guard lets their own record through

        when(accessGuard.isSelfOrAdmin(anyLong())).thenReturn(false);
        writes(section, 403);

        mvc.perform(get(base(section))).andExpect(status().isOk()); // the guard lets their own record through
        doThrow(new AccessDeniedException("own records only")).when(accessGuard).assertSelfOrPrivileged(anyLong());
        mvc.perform(get(base(section))).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void aRefusedEmployeeNeverReachesTheService() throws Exception {
        doThrow(new AccessDeniedException("own records only")).when(accessGuard).assertSelfOrPrivileged(anyLong());

        mvc.perform(get(base("dependants"))).andExpect(status().isForbidden());

        verifyNoInteractions(dependants);
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void dropdownsAreForHrAdmin() throws Exception {
        for (String path : new String[] {"relations", "languages", "language-levels", "education-levels"}) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isOk());
        }
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void dropdownsAreOpenToHrManagerToo() throws Exception {
        for (String path : new String[] {"relations", "languages", "language-levels", "education-levels"}) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isOk());
        }
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void professionsDropdownIsOpenToHrAdmin() throws Exception {
        mvc.perform(get("/api/v1/lookups/professions")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void professionsDropdownIsOpenToHrManager() throws Exception {
        mvc.perform(get("/api/v1/lookups/professions")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void professionsDropdownIsForbiddenToEmployees() throws Exception {
        mvc.perform(get("/api/v1/lookups/professions")).andExpect(status().isForbidden());
    }

    /** The job-details form picks these: HR_ADMIN and HR_MANAGER, nobody else. */
    private static final String[] JOB_FORM_LOOKUPS = {"specializations", "contract-types"};

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void jobFormLookupsAreOpenToHrAdmin() throws Exception {
        for (String path : JOB_FORM_LOOKUPS) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isOk());
        }
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void jobFormLookupsAreOpenToHrManager() throws Exception {
        for (String path : JOB_FORM_LOOKUPS) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isOk());
        }
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void jobFormLookupsAreForbiddenToEmployees() throws Exception {
        for (String path : JOB_FORM_LOOKUPS) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void dropdownsAreOpenToEmployees() throws Exception {
        for (String path : new String[] {"relations", "languages", "language-levels", "education-levels"}) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isOk());
        }
    }

    /** The employee and address forms read these: HR_MANAGER as well as HR_ADMIN, nobody else. */
    private static final String[] FORM_LOOKUPS = {"nationalities", "religions", "countries", "provinces", "cities"};

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void formLookupsAreOpenToHrAdmin() throws Exception {
        for (String path : FORM_LOOKUPS) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isOk());
        }
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void formLookupsAreOpenToHrManager() throws Exception {
        for (String path : FORM_LOOKUPS) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isOk());
        }
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void addressLookupsAreOpenToEmployeesButTheOtherFormListsAreNot() throws Exception {
        for (String path : new String[] {"countries", "provinces", "cities"}) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isOk());
        }
        for (String path : new String[] {"nationalities", "religions"}) {
            mvc.perform(get("/api/v1/lookups/" + path)).andExpect(status().isForbidden());
        }
    }

    // ── Beneficiaries (M4): read like the family records, change by HR_ADMIN only ──

    private static final String BENEFICIARIES = "/api/v1/employees/10/beneficiaries";
    private static final String SHARES = "{\"shares\":[{\"dependantId\":1,\"sharePercent\":100}]}";

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void hrAdminReadsAndChangesBeneficiaries() throws Exception {
        mvc.perform(get(BENEFICIARIES)).andExpect(status().isOk());
        mvc.perform(put(BENEFICIARIES).contentType("application/json").content(SHARES)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void hrManagerReadsButCannotChangeBeneficiaries() throws Exception {
        mvc.perform(get(BENEFICIARIES)).andExpect(status().isOk());
        mvc.perform(put(BENEFICIARIES).contentType("application/json").content(SHARES)).andExpect(status().isForbidden());
        verify(beneficiaries, never()).save(anyLong(), any());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeReadsOnlyTheirOwnBeneficiaries_andCannotChangeThemEvenTheirOwn() throws Exception {
        when(accessGuard.isSelfOrAdmin(anyLong())).thenReturn(true);
        mvc.perform(get(BENEFICIARIES)).andExpect(status().isOk());
        mvc.perform(put(BENEFICIARIES).contentType("application/json").content(SHARES)).andExpect(status().isForbidden());

        doThrow(new AccessDeniedException("own records only")).when(accessGuard).assertSelfOrPrivileged(anyLong());
        mvc.perform(get(BENEFICIARIES)).andExpect(status().isForbidden());
        verify(beneficiaries, never()).save(anyLong(), any());
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void aShareOverOneHundredOrWithThreeDecimalsIsABadRequest() throws Exception {
        mvc.perform(put(BENEFICIARIES).contentType("application/json")
            .content("{\"shares\":[{\"dependantId\":1,\"sharePercent\":100.5}]}")).andExpect(status().isBadRequest());
        mvc.perform(put(BENEFICIARIES).contentType("application/json")
            .content("{\"shares\":[{\"dependantId\":1,\"sharePercent\":33.333}]}")).andExpect(status().isBadRequest());
        verify(beneficiaries, never()).save(anyLong(), any());
    }
}

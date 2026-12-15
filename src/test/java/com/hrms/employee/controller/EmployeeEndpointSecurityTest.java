package com.hrms.employee.controller;

import com.hrms.auth.security.EmployeeAccessGuard;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.GlobalExceptionHandler;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.dto.response.EmployeeDetailResponse;
import com.hrms.employee.dto.response.EmployeeResponse;
import com.hrms.employee.dto.response.IdentityInfoResponse;
import com.hrms.employee.service.EmployeeExitDetailsService;
import com.hrms.employee.service.EmploymentPolicyService;
import com.hrms.employee.service.EmployeeService;
import com.hrms.employee.service.IdentityInfoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Checks the role rules ({@code @PreAuthorize}) and the way the shared exception handler turns
 * access/business/not-found errors into HTTP statuses for the employee endpoints. The security
 * filter chain itself (JWT) is not part of this test.
 */
@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = EmployeeEndpointSecurityTest.TestConfig.class)
class EmployeeEndpointSecurityTest {

    // Deliberately not annotated @Configuration: the application component-scans com.hrms.employee.controller
    // and would otherwise pick this class up (and its mock beans) in EmployeeApplicationTests.
    @EnableWebMvc
    @EnableMethodSecurity
    static class TestConfig {
        @Bean EmployeeService employeeService() { return mock(EmployeeService.class); }
        @Bean IdentityInfoService identityInfoService() { return mock(IdentityInfoService.class); }
        @Bean("employeeAccessGuard") EmployeeAccessGuard accessGuard() { return mock(EmployeeAccessGuard.class); }
        @Bean GlobalExceptionHandler globalExceptionHandler() { return new GlobalExceptionHandler(); }

        @Bean EmployeeController employeeController(EmployeeService s, EmployeeAccessGuard g) {
            return new EmployeeController(s, g);
        }
        @Bean EmployeeIdentityInfoController identityController(IdentityInfoService s, EmployeeAccessGuard g) {
            return new EmployeeIdentityInfoController(s, g);
        }
        @Bean EmployeeExitDetailsService exitDetailsService() { return mock(EmployeeExitDetailsService.class); }
        @Bean EmployeeExitDetailsController exitDetailsController(EmployeeExitDetailsService s) {
            return new EmployeeExitDetailsController(s);
        }
        @Bean EmploymentPolicyService employmentPolicyService() { return mock(EmploymentPolicyService.class); }
        @Bean EmploymentPolicyController employmentPolicyController(EmploymentPolicyService s) {
            return new EmploymentPolicyController(s);
        }
    }

    @Autowired WebApplicationContext context;
    @Autowired EmployeeService employeeService;
    @Autowired IdentityInfoService identityService;
    @Autowired EmployeeAccessGuard accessGuard;
    @Autowired EmployeeExitDetailsService exitDetails;
    @Autowired EmploymentPolicyService employmentPolicy;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(employeeService, identityService, accessGuard, exitDetails, employmentPolicy);
        when(accessGuard.isSelfOrAdmin(anyLong())).thenReturn(true); // a caller on their own record, or HR_ADMIN
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private static final String IDENTITY_BODY = "{\"nationalId\":\"123456789\",\"passportNumber\":\"P1234567\"}";

    // ── Identity: read ──────────────────────────────────────

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeReadingSomeoneElsesIdentityIsForbidden() throws Exception {
        doThrow(new AccessDeniedException("own records only")).when(accessGuard).assertSelfOrPrivileged(8L);

        mvc.perform(get("/api/v1/employees/8/identity"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(identityService);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCanReadTheirOwnIdentity() throws Exception {
        when(identityService.getIdentityInfo(7L)).thenReturn(
            IdentityInfoResponse.builder().employeeId(7L).nationalId("123456789").masked(false).build());

        mvc.perform(get("/api/v1/employees/7/identity"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.nationalId").value("123456789"))
            .andExpect(jsonPath("$.data.masked").value(false));
        verify(accessGuard).assertSelfOrPrivileged(7L);
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void hrManagerReadsIdentityButGetsMaskedValues() throws Exception {
        when(identityService.getIdentityInfo(7L)).thenReturn(
            IdentityInfoResponse.builder().employeeId(7L).nationalId("*****6789").masked(true).build());

        mvc.perform(get("/api/v1/employees/7/identity"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.nationalId").value("*****6789"))
            .andExpect(jsonPath("$.data.masked").value(true));
    }

    // ── Identity: write ─────────────────────────────────────

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void hrManagerCannotWriteIdentityData_evenTheirOwn() throws Exception {
        // isSelfOrAdmin answers true in setUp (as for a caller on their own record): the role alone must refuse.
        mvc.perform(put("/api/v1/employees/7/identity")
                .contentType(MediaType.APPLICATION_JSON).content(IDENTITY_BODY))
            .andExpect(status().isForbidden());
        verifyNoInteractions(identityService);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotWriteSomeoneElsesIdentityData() throws Exception {
        when(accessGuard.isSelfOrAdmin(anyLong())).thenReturn(false);
        mvc.perform(put("/api/v1/employees/7/identity")
                .contentType(MediaType.APPLICATION_JSON).content(IDENTITY_BODY))
            .andExpect(status().isForbidden());
        verifyNoInteractions(identityService);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotWriteTheirOwnIdentityData_onlyHrAdminChangesIdentityNumbers() throws Exception {
        // isSelfOrAdmin answers true in setUp: the record is the caller's own, and the write is still refused.
        mvc.perform(put("/api/v1/employees/7/identity")
                .contentType(MediaType.APPLICATION_JSON).content(IDENTITY_BODY))
            .andExpect(status().isForbidden());
        verifyNoInteractions(identityService);
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void hrAdminCanWriteIdentityData() throws Exception {
        when(identityService.saveIdentityInfo(anyLong(), any())).thenReturn(
            IdentityInfoResponse.builder().employeeId(7L).nationalId("123456789").masked(false).build());

        mvc.perform(put("/api/v1/employees/7/identity")
                .contentType(MediaType.APPLICATION_JSON).content(IDENTITY_BODY))
            .andExpect(status().isOk());
        verify(identityService).saveIdentityInfo(anyLong(), any());
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void identityWithoutTheNationalIdOrThePassportNumberIsRefusedAndNothingIsSaved() throws Exception {
        for (String body : new String[] {"{}", "{\"nationalId\":\"123456789\"}", "{\"passportNumber\":\"P1234567\"}",
                "{\"nationalId\":\"   \",\"passportNumber\":\"P1234567\"}"}) {
            mvc.perform(put("/api/v1/employees/7/identity").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
        verify(identityService, never()).saveIdentityInfo(anyLong(), any());
    }

    // ── Employee endpoints: role rules ──────────────────────

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void hrManagerCannotDeactivateOrReactivate() throws Exception {
        mvc.perform(delete("/api/v1/employees/5")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/employees/5/reactivate")).andExpect(status().isForbidden());
        verifyNoInteractions(employeeService);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotListEmployees() throws Exception {
        mvc.perform(post("/api/v1/employees/search").contentType(MediaType.APPLICATION_JSON).content("{\"page\":0,\"size\":10}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(employeeService);
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void hrAdminDeactivatesWithAnExitStatus() throws Exception {
        mvc.perform(delete("/api/v1/employees/5").param("exitStatus", "RESIGNED"))
            .andExpect(status().isOk());
        verify(employeeService).deactivateEmployee(eq(5L), any());
    }

    // ── Shared exception handler mapping ────────────────────

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void businessRuleViolationsAreNotServerErrors() throws Exception {
        doThrow(new BusinessRuleException("CANNOT_DEACTIVATE_SELF", "You cannot deactivate your own account."))
            .when(employeeService).deactivateEmployee(eq(5L), any());

        mvc.perform(delete("/api/v1/employees/5"))
            .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void uniqueConstraintViolationIsAConflict() throws Exception {
        doThrow(new org.springframework.dao.DataIntegrityViolationException("could not execute statement",
                new java.sql.SQLException("ORA-00001: unique constraint (HRMS.UQ_EMPLOYEES_WORK_EMAIL) violated")))
            .when(employeeService).deactivateEmployee(eq(5L), any());

        mvc.perform(delete("/api/v1/employees/5"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("Work email address is already registered."));
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void unexpectedErrorsReturnAGenericMessage() throws Exception {
        doThrow(new IllegalStateException("secret internal detail"))
            .when(employeeService).deactivateEmployee(eq(5L), any());

        mvc.perform(delete("/api/v1/employees/5"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret internal detail"))));
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void unsupportedMethodIsNotAServerError() throws Exception {
        mvc.perform(patch("/api/v1/employees/5/identity")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void missingEmployeeIsNotFound() throws Exception {
        doThrow(new ResourceNotFoundException("Employee", "id", 5L))
            .when(employeeService).deactivateEmployee(eq(5L), any());

        mvc.perform(delete("/api/v1/employees/5")).andExpect(status().isNotFound());
    }

    // ── Profile: read by id ─────────────────────────────────

    private void profileOf7WithNotes() {
        when(employeeService.getEmployeeById(7L)).thenReturn(
            EmployeeDetailResponse.builder().employeeId(7L).employeeCode("EMP-2026-000007").notes("HR only").build());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeReadsTheirOwnProfileWithoutTheHrNotes() throws Exception {
        profileOf7WithNotes();

        mvc.perform(get("/api/v1/employees/7"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.employeeId").value(7))
            .andExpect(jsonPath("$.data.notes").doesNotExist());
        verify(accessGuard).assertSelfOrPrivileged(7L);
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeReadingSomeoneElsesProfileIsForbiddenAndNeverReachesTheService() throws Exception {
        doThrow(new AccessDeniedException("own records only")).when(accessGuard).assertSelfOrPrivileged(8L);

        mvc.perform(get("/api/v1/employees/8")).andExpect(status().isForbidden());
        verify(employeeService, never()).getEmployeeById(anyLong());
    }

    @Test
    @WithMockUser(roles = "GENERAL_MANAGER")
    void generalManagerReadsTheirOwnProfileWithoutTheHrNotes() throws Exception {
        profileOf7WithNotes();

        mvc.perform(get("/api/v1/employees/7"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.notes").doesNotExist());
        verify(accessGuard).assertSelfOrPrivileged(7L);
    }

    @Test
    @WithMockUser(roles = "CEO")
    void ceoReadsTheirOwnProfileByCode() throws Exception {
        when(employeeService.getEmployeeByCode("EMP-2026-000007"))
            .thenReturn(EmployeeResponse.builder().id(7L).employeeCode("EMP-2026-000007").build());

        mvc.perform(get(CODE_URL)).andExpect(status().isOk());
        verify(accessGuard).assertSelfOrPrivileged(7L);
    }

    @Test
    @WithMockUser(roles = "CEO")
    void ceoCannotReadSomeoneElsesProfile() throws Exception {
        doThrow(new AccessDeniedException("own records only")).when(accessGuard).assertSelfOrPrivileged(8L);

        mvc.perform(get("/api/v1/employees/8")).andExpect(status().isForbidden());
        verify(employeeService, never()).getEmployeeById(anyLong());
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void hrManagerReadsAnyProfileIncludingTheHrNotes() throws Exception {
        profileOf7WithNotes();
        when(accessGuard.isHrStaff()).thenReturn(true);

        mvc.perform(get("/api/v1/employees/7"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.notes").value("HR only"));
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void hrAdminReadsAnyProfileIncludingTheHrNotes() throws Exception {
        profileOf7WithNotes();
        when(accessGuard.isHrStaff()).thenReturn(true);

        mvc.perform(get("/api/v1/employees/7"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.notes").value("HR only"));
    }

    @Test
    @WithMockUser(roles = "SYSTEM_ADMIN")
    void systemAdminCannotReadProfiles() throws Exception {
        mvc.perform(get("/api/v1/employees/7")).andExpect(status().isForbidden());
        verifyNoInteractions(employeeService);
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void missingProfileIsNotFound() throws Exception {
        when(employeeService.getEmployeeById(99L)).thenThrow(new ResourceNotFoundException("Employee", "id", 99L));

        mvc.perform(get("/api/v1/employees/99")).andExpect(status().isNotFound());
    }

    // ── Profile: read by employee code ──────────────────────

    private static final String CODE_URL = "/api/v1/employees/code/EMP-2026-000007";

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeReadsTheirOwnProfileByCode() throws Exception {
        when(employeeService.getEmployeeByCode("EMP-2026-000007"))
            .thenReturn(EmployeeResponse.builder().id(7L).employeeCode("EMP-2026-000007").build());

        mvc.perform(get(CODE_URL)).andExpect(status().isOk());
        verify(accessGuard).assertSelfOrPrivileged(7L);  // checked against the record actually found
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeReadingSomeoneElsesCodeIsForbidden() throws Exception {
        when(employeeService.getEmployeeByCode("EMP-2026-000007"))
            .thenReturn(EmployeeResponse.builder().id(7L).employeeCode("EMP-2026-000007").build());
        doThrow(new AccessDeniedException("own records only")).when(accessGuard).assertSelfOrPrivileged(7L);

        mvc.perform(get(CODE_URL)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeGuessingAnUnknownCodeGetsForbiddenNotNotFound() throws Exception {
        when(employeeService.getEmployeeByCode("EMP-2026-000007"))
            .thenThrow(new ResourceNotFoundException("Employee", "code", "EMP-2026-000007"));
        doThrow(new AccessDeniedException("own records only")).when(accessGuard).assertSelfOrPrivileged(null);

        // 403 for unknown and someone else's codes alike, so an employee cannot learn which codes exist.
        mvc.perform(get(CODE_URL)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void hrAdminGetsNotFoundForAnUnknownCode() throws Exception {
        when(employeeService.getEmployeeByCode("EMP-2026-000007"))
            .thenThrow(new ResourceNotFoundException("Employee", "code", "EMP-2026-000007"));

        mvc.perform(get(CODE_URL)).andExpect(status().isNotFound());
    }

    // ── Exit details (M5): HR staff read, HR_ADMIN changes, the employee never sees them ──

    private static final String EXIT = "/api/v1/employees/7/exit-details";
    private static final String EXIT_BODY = "{\"exitDate\":\"2026-11-30\",\"exitReason\":\"Moved\",\"version\":1}";

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void hrAdminReadsAndRecordsExitDetails() throws Exception {
        mvc.perform(get(EXIT)).andExpect(status().isOk());
        mvc.perform(put(EXIT).contentType(MediaType.APPLICATION_JSON).content(EXIT_BODY)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void hrManagerReadsButCannotRecordExitDetails() throws Exception {
        mvc.perform(get(EXIT)).andExpect(status().isOk());
        mvc.perform(put(EXIT).contentType(MediaType.APPLICATION_JSON).content(EXIT_BODY)).andExpect(status().isForbidden());
        verify(exitDetails, never()).save(anyLong(), any());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCannotReadOrRecordExitDetails_evenTheirOwn() throws Exception {
        mvc.perform(get(EXIT)).andExpect(status().isForbidden());
        mvc.perform(put(EXIT).contentType(MediaType.APPLICATION_JSON).content(EXIT_BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(exitDetails);
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void anOverlongOrInvisibleCharacterReasonIsABadRequest() throws Exception {
        String longReason = "{\"exitReason\":\"" + "x".repeat(501) + "\",\"version\":1}";
        mvc.perform(put(EXIT).contentType(MediaType.APPLICATION_JSON).content(longReason)).andExpect(status().isBadRequest());
        mvc.perform(put(EXIT).contentType(MediaType.APPLICATION_JSON)
            .content("{\"exitReason\":\"a\u200Bb\",\"version\":1}")).andExpect(status().isBadRequest());
        mvc.perform(put(EXIT).contentType(MediaType.APPLICATION_JSON)
            .content("{\"exitReason\":\"line one\\nline two\",\"version\":1}")).andExpect(status().isOk());
        verify(exitDetails, times(1)).save(anyLong(), any());
    }

    // ── Employment policy (M6): everyone reads the retirement age, only HR_ADMIN changes it ──

    private static final String POLICY = "/api/v1/employment-policy";

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void anEmployeeReadsThePolicyButCannotChangeIt() throws Exception {
        mvc.perform(get(POLICY)).andExpect(status().isOk());
        mvc.perform(put(POLICY).contentType(MediaType.APPLICATION_JSON).content("{\"retirementAge\":65,\"version\":1}"))
            .andExpect(status().isForbidden());
        verify(employmentPolicy, never()).update(any());
    }

    @Test
    @WithMockUser(roles = "HR_MANAGER")
    void hrManagerCannotChangeThePolicy() throws Exception {
        mvc.perform(put(POLICY).contentType(MediaType.APPLICATION_JSON).content("{\"retirementAge\":65,\"version\":1}"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void hrAdminChangesThePolicy_withinFiftyToSeventyFive() throws Exception {
        mvc.perform(put(POLICY).contentType(MediaType.APPLICATION_JSON).content("{\"retirementAge\":65,\"version\":1}"))
            .andExpect(status().isOk());
        mvc.perform(put(POLICY).contentType(MediaType.APPLICATION_JSON).content("{\"retirementAge\":49,\"version\":1}"))
            .andExpect(status().isBadRequest());
        mvc.perform(put(POLICY).contentType(MediaType.APPLICATION_JSON).content("{\"retirementAge\":76,\"version\":1}"))
            .andExpect(status().isBadRequest());
        verify(employmentPolicy, times(1)).update(any());
    }
}

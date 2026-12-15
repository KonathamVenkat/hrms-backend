package com.hrms.employee.service;

import com.hrms.auth.security.EmployeeAccessGuard;
import com.hrms.auth.service.AuditTrail;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.dto.request.IdentityInfoRequest;
import com.hrms.employee.dto.response.IdentityInfoResponse;
import com.hrms.employee.entity.EmployeeIdentityInfo;
import com.hrms.employee.repository.EmployeeIdentityInfoRepository;
import com.hrms.employee.repository.EmployeeRepository;
import com.hrms.employee.service.impl.IdentityInfoServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdentityInfoServiceImplTest {

    @Mock EmployeeIdentityInfoRepository identityRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock EmployeeAccessGuard accessGuard;
    @Mock AuditTrail audit;

    IdentityInfoServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new IdentityInfoServiceImpl(identityRepository, employeeRepository, accessGuard, audit);
    }

    private EmployeeIdentityInfo record() {
        return EmployeeIdentityInfo.builder()
            .employeeIdentityId(1L).employeeId(5L)
            .nationalId("123456789").passportNumber("P1234567").taxId("TAX-99887766")
            .socialSecurityNumber("SSN-4455").drivingLicenseNumber("DL9876")
            .visaNumber("V-5544332").visaType("Work").workPermitNumber("WP-778899")
            .biometricId("BIO12").visaExpiryDate(LocalDate.now().plusDays(10))
            .build();
    }

    // ── Masking ─────────────────────────────────────────────

    @Test
    void maskKeepsOnlyTheLastFourCharacters() {
        assertEquals("*****6789", IdentityInfoServiceImpl.mask("123456789"));
        assertEquals("****", IdentityInfoServiceImpl.mask("1234"));   // short values fully masked
        assertEquals("**", IdentityInfoServiceImpl.mask("12"));
        assertNull(IdentityInfoServiceImpl.mask(null));
        assertEquals(" ", IdentityInfoServiceImpl.mask(" "));
    }

    @Test
    void viewerWithoutPermissionGetsMaskedNumbersAndAFlag() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(accessGuard.canViewUnmasked(5L)).thenReturn(false);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(record()));

        IdentityInfoResponse r = service.getIdentityInfo(5L);

        assertTrue(r.getMasked());
        assertEquals("*****6789", r.getNationalId());
        assertEquals("****4567", r.getPassportNumber());
        assertEquals("********7766", r.getTaxId());
        assertTrue(r.getSocialSecurityNumber().endsWith("4455") && r.getSocialSecurityNumber().startsWith("*"));
        assertTrue(r.getDrivingLicenseNumber().endsWith("9876") && r.getDrivingLicenseNumber().startsWith("*"));
        assertTrue(r.getVisaNumber().endsWith("4332") && r.getVisaNumber().startsWith("*"));
        assertTrue(r.getWorkPermitNumber().endsWith("8899") && r.getWorkPermitNumber().startsWith("*"));
        assertEquals("*IO12", r.getBiometricId());
    }

    @Test
    void maskedViewStillShowsVisaTypeAndExpiryInformation() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(accessGuard.canViewUnmasked(5L)).thenReturn(false);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(record()));

        IdentityInfoResponse r = service.getIdentityInfo(5L);

        assertEquals("Work", r.getVisaType());
        assertNotNull(r.getVisaExpiryDate());
        assertTrue(r.getVisaExpiringSoon());
    }

    @Test
    void hrAdminOrTheEmployeeGetsRealValues() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(accessGuard.canViewUnmasked(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(record()));

        IdentityInfoResponse r = service.getIdentityInfo(5L);

        assertFalse(r.getMasked());
        assertEquals("123456789", r.getNationalId());
        assertEquals("P1234567", r.getPassportNumber());
        assertEquals("BIO12", r.getBiometricId());
    }

    @Test
    void employeeWithNoRecordGetsAnEmptyShell() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(accessGuard.canViewUnmasked(5L)).thenReturn(false);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());

        IdentityInfoResponse r = service.getIdentityInfo(5L);

        assertEquals(5L, r.getEmployeeId());
        assertNull(r.getNationalId());
    }

    @Test
    void unknownEmployeeIsNotFound() {
        when(employeeRepository.existsById(5L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.getIdentityInfo(5L));
        verifyNoInteractions(identityRepository);
    }

    // ── Save ────────────────────────────────────────────────


    @Test
    void savingFromAStaleScreenIsRefused() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        EmployeeIdentityInfo current = record();
        current.setVersion(4L);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(current));
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setNationalId("123456789");
        req.setVersion(3L);

        assertThrows(org.springframework.dao.OptimisticLockingFailureException.class,
            () -> service.saveIdentityInfo(5L, req));
        verify(identityRepository, never()).saveAndFlush(any());
    }
    @Test
    void updatingAnExistingRecordWithoutAVersionIsRefused() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(record()));
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setNationalId("123456789");

        var ex = assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, req));

        assertEquals("VERSION_REQUIRED", ex.getRuleCode());
        verify(identityRepository, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void aSaveIsAuditedWithTheNamesOfTheChangedFieldsNeverTheirValues() {
        EmployeeIdentityInfo existing = record();
        existing.setVersion(3L);
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(existing));
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setVersion(3L);
        req.setNationalId("123456789");        // same as stored
        req.setPassportNumber("P1234567");     // same as stored
        req.setTaxId("TAX-NEW-0000");          // changed
        req.setVisaNumber("V-5544332");
        req.setVisaType("Work");
        req.setVisaExpiryDate(existing.getVisaExpiryDate());
        req.setWorkPermitNumber("WP-778899");
        req.setSocialSecurityNumber("SSN-4455");
        req.setDrivingLicenseNumber("DL9876");
        req.setBiometricId("BIO12");

        service.saveIdentityInfo(5L, req);

        var detail = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(audit).record(eq("EMPLOYEE_IDENTITY_SAVED"), eq("EMPLOYEE_IDENTITY"), eq(5L), detail.capture());
        assertEquals("updated: taxId", detail.getValue());
        assertFalse(detail.getValue().contains("TAX-NEW-0000"));
    }

    @Test
    void creatingTheFirstRecordIsAuditedToo() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setNationalId("123456789");

        service.saveIdentityInfo(5L, req);

        verify(audit).record("EMPLOYEE_IDENTITY_SAVED", "EMPLOYEE_IDENTITY", 5L, "created");
    }

    @Test
    void saveReturnsRealValuesNotMaskedOnes() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setNationalId("  123456789 ");

        IdentityInfoResponse r = service.saveIdentityInfo(5L, req);

        assertFalse(r.getMasked());
        assertEquals("123456789", r.getNationalId());   // trimmed, not masked
    }

    @Test
    void duplicateNationalIdOnAnotherEmployeeIsRejected() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.existsByNationalIdAndEmployeeIdNot("123456789", 5L)).thenReturn(true);
        when(accessGuard.isHrAdmin()).thenReturn(true);
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setNationalId("123456789");

        BusinessRuleException ex =
            assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, req));
        assertEquals("DUPLICATE_NATIONAL_ID", ex.getRuleCode());
        verify(identityRepository, never()).saveAndFlush(any());
    }

    @Test
    void visaExpiryBeforeIssueIsRejected() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setVisaIssueDate(LocalDate.of(2026, 5, 1));
        req.setVisaExpiryDate(LocalDate.of(2026, 4, 1));

        BusinessRuleException ex =
            assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, req));
        assertEquals("INVALID_VISA_DATES", ex.getRuleCode());
    }

    // ── Passport issue date, expiry date and place of issue (V35, go-live list M1) ──

    private IdentityInfoRequest passport(LocalDate issued, LocalDate expires, String place) {
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setPassportIssueDate(issued);
        req.setPassportExpiryDate(expires);
        req.setPassportIssuePlace(place);
        return req;
    }

    @Test
    void passportDatesAndPlaceAreStoredTrimmed_andReturned() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));

        IdentityInfoResponse r = service.saveIdentityInfo(5L,
            passport(LocalDate.of(2022, 3, 1), LocalDate.of(2032, 2, 28), "  Juba "));

        assertEquals(LocalDate.of(2022, 3, 1), r.getPassportIssueDate());
        assertEquals(LocalDate.of(2032, 2, 28), r.getPassportExpiryDate());
        assertEquals("Juba", r.getPassportIssuePlace());
        assertFalse(r.getPassportExpiringSoon());
    }

    @Test
    void anUpdateOverwritesThePassportFields_andEmptyClearsThem() {
        EmployeeIdentityInfo existing = record();
        existing.setVersion(3L);
        existing.setPassportIssueDate(LocalDate.of(2015, 1, 1));
        existing.setPassportExpiryDate(LocalDate.of(2025, 1, 1));
        existing.setPassportIssuePlace("Khartoum");
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(existing));
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest req = passport(LocalDate.of(2025, 2, 1), null, " ");
        req.setVersion(3L);

        service.saveIdentityInfo(5L, req);

        assertEquals(LocalDate.of(2025, 2, 1), existing.getPassportIssueDate());
        assertNull(existing.getPassportExpiryDate());
        assertNull(existing.getPassportIssuePlace());
        verify(audit).record(eq("EMPLOYEE_IDENTITY_SAVED"), eq("EMPLOYEE_IDENTITY"), eq(5L),
            argThat((String d) -> d.contains("passportIssueDate") && d.contains("passportExpiryDate")
                && d.contains("passportIssuePlace") && !d.contains("Khartoum")));
    }

    @Test
    void aPassportExpiringBeforeItWasIssuedIsRejected_butTheSameDayIsFine() {
        when(employeeRepository.existsById(5L)).thenReturn(true);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L,
            passport(LocalDate.of(2022, 3, 1), LocalDate.of(2022, 2, 28), null)));
        assertEquals("INVALID_PASSPORT_DATES", ex.getRuleCode());

        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        assertDoesNotThrow(() -> service.saveIdentityInfo(5L,
            passport(LocalDate.of(2022, 3, 1), LocalDate.of(2022, 3, 1), null)));
    }

    @Test
    void aPassportIssuedInTheFutureIsRejected() {
        when(employeeRepository.existsById(5L)).thenReturn(true);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L,
            passport(LocalDate.now().plusDays(1), null, null)));
        assertEquals("INVALID_PASSPORT_ISSUE_DATE", ex.getRuleCode());
    }

    @Test
    void anExpiredPassportCanStillBeSaved() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));

        IdentityInfoResponse r = service.saveIdentityInfo(5L,
            passport(LocalDate.of(2010, 1, 1), LocalDate.of(2020, 1, 1), null));

        assertEquals(LocalDate.of(2020, 1, 1), r.getPassportExpiryDate());
        assertFalse(r.getPassportExpiringSoon(), "expired is not 'expiring soon'; the screen shows it as expired");
    }

    @Test
    void aPassportRunningOutWithinSixtyDaysIsFlagged_evenInTheMaskedView() {
        EmployeeIdentityInfo info = record();
        info.setPassportExpiryDate(LocalDate.now().plusDays(60));
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(accessGuard.canViewUnmasked(5L)).thenReturn(false);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(info));

        IdentityInfoResponse r = service.getIdentityInfo(5L);

        assertTrue(r.getPassportExpiringSoon());
        assertEquals(LocalDate.now().plusDays(60), r.getPassportExpiryDate());
        info.setPassportExpiryDate(LocalDate.now().plusDays(61));
        assertFalse(service.getIdentityInfo(5L).getPassportExpiringSoon());
    }

    // ── National-ID details and residence (V5 columns now mapped, V17 residence valid-until) ──

    @Test
    void nationalIdDetailsAndResidenceAreStoredTrimmed_andReturnedToTheAdmin() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setNationalIdType(" By birth ");
        req.setNationalIdIssueDate(LocalDate.of(1986, 9, 22));
        req.setNationalIdIssuePlace(" Omdurman ");
        req.setResidenceDate(LocalDate.of(2020, 1, 1));
        req.setResidencePlace(" Wad Balal ");
        req.setResidenceValidUntil(LocalDate.of(2030, 1, 1));

        IdentityInfoResponse r = service.saveIdentityInfo(5L, req);

        assertEquals("By birth", r.getNationalIdType());
        assertEquals(LocalDate.of(1986, 9, 22), r.getNationalIdIssueDate());
        assertEquals("Omdurman", r.getNationalIdIssuePlace());
        assertEquals("Wad Balal", r.getResidencePlace());
        assertEquals(LocalDate.of(2030, 1, 1), r.getResidenceValidUntil());
    }

    @Test
    void updatingAnExistingRecordOverwritesTheResidenceFields_andEmptyClearsThem() {
        EmployeeIdentityInfo existing = EmployeeIdentityInfo.builder().employeeId(5L).version(3L)
            .nationalIdType("Old").residencePlace("Old place").residenceValidUntil(LocalDate.of(2025, 1, 1)).build();
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(existing));
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setVersion(3L);
        req.setNationalIdType(" New ");
        req.setResidencePlace("  ");

        service.saveIdentityInfo(5L, req);

        assertEquals("New", existing.getNationalIdType());
        assertNull(existing.getResidencePlace());
        assertNull(existing.getResidenceValidUntil());
    }

    @Test
    void residenceValidUntilBeforeTheResidenceDateIsRejected_butTheSameDayIsFine() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        IdentityInfoRequest backwards = new IdentityInfoRequest();
        backwards.setResidenceDate(LocalDate.of(2026, 5, 2));
        backwards.setResidenceValidUntil(LocalDate.of(2026, 5, 1));

        BusinessRuleException ex =
            assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, backwards));
        assertEquals("INVALID_RESIDENCE_DATES", ex.getRuleCode());
        verify(identityRepository, never()).saveAndFlush(any());

        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest sameDay = new IdentityInfoRequest();
        sameDay.setResidenceDate(LocalDate.of(2026, 5, 1));
        sameDay.setResidenceValidUntil(LocalDate.of(2026, 5, 1));
        assertDoesNotThrow(() -> service.saveIdentityInfo(5L, sameDay));
    }

    @Test
    void aNationalIdIssuedInTheFutureIsRejected() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setNationalIdIssueDate(LocalDate.now().plusDays(1));

        BusinessRuleException ex =
            assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, req));
        assertEquals("INVALID_NATIONAL_ID_DATES", ex.getRuleCode());
    }

    // ── Duplicate numbers ───────────────────────────────────

    private IdentityInfoRequest passportRequest(String passport) {
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setPassportNumber(passport);
        return req;
    }

    @Test
    void aNumberIsComparedTrimmedAndUpperCased() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.existsByPassportNumberAndEmployeeIdNot("AB123", 5L)).thenReturn(true);
        when(accessGuard.isHrAdmin()).thenReturn(true);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
            () -> service.saveIdentityInfo(5L, passportRequest("  ab123 ")));

        assertEquals("DUPLICATE_PASSPORT", ex.getRuleCode());
        verify(identityRepository, never()).saveAndFlush(any());
    }

    @Test
    void anHrAdminIsToldWhichNumberClashes_everyoneElseGetsOneGenericRefusal() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.existsByNationalIdAndEmployeeIdNot("N-1", 5L)).thenReturn(true);
        when(identityRepository.existsByVisaNumberAndEmployeeIdNot("V-9", 5L)).thenReturn(true);
        IdentityInfoRequest nationalId = new IdentityInfoRequest();
        nationalId.setNationalId("n-1");
        IdentityInfoRequest visa = new IdentityInfoRequest();
        visa.setVisaNumber("v-9");

        when(accessGuard.isHrAdmin()).thenReturn(false);
        assertEquals("IDENTITY_NOT_ACCEPTED",
            assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, nationalId)).getRuleCode());
        assertEquals("IDENTITY_NOT_ACCEPTED",
            assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, visa)).getRuleCode());

        when(accessGuard.isHrAdmin()).thenReturn(true);
        assertEquals("DUPLICATE_NATIONAL_ID",
            assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, nationalId)).getRuleCode());
        assertEquals("DUPLICATE_VISA",
            assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L, visa)).getRuleCode());
    }

    @Test
    void anEmptyOrBlankNumberIsNeverComparedWithTheOthers() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest req = passportRequest("   ");
        req.setWorkPermitNumber("");

        service.saveIdentityInfo(5L, req);

        verify(identityRepository, never()).existsByPassportNumberAndEmployeeIdNot(any(), any());
        verify(identityRepository, never()).existsByWorkPermitNumberAndEmployeeIdNot(any(), any());
    }

    // ── National ID expiry date (V36, go-live list M2) ──

    private IdentityInfoRequest nationalId(LocalDate issued, LocalDate expires) {
        IdentityInfoRequest req = new IdentityInfoRequest();
        req.setNationalIdIssueDate(issued);
        req.setNationalIdExpiryDate(expires);
        return req;
    }

    @Test
    void nationalIdExpiryIsStoredAndReturned() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));

        IdentityInfoResponse r = service.saveIdentityInfo(5L,
            nationalId(LocalDate.of(2021, 6, 1), LocalDate.of(2031, 5, 31)));

        assertEquals(LocalDate.of(2031, 5, 31), r.getNationalIdExpiryDate());
        assertFalse(r.getNationalIdExpiringSoon());
    }

    @Test
    void anUpdateOverwritesTheNationalIdExpiry_andEmptyClearsIt() {
        EmployeeIdentityInfo existing = record();
        existing.setVersion(3L);
        existing.setNationalIdExpiryDate(LocalDate.of(2030, 1, 1));
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(existing));
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        IdentityInfoRequest req = nationalId(null, null);
        req.setVersion(3L);

        service.saveIdentityInfo(5L, req);

        assertNull(existing.getNationalIdExpiryDate());
        verify(audit).record(eq("EMPLOYEE_IDENTITY_SAVED"), eq("EMPLOYEE_IDENTITY"), eq(5L),
            argThat((String d) -> d.contains("nationalIdExpiryDate")));
    }

    @Test
    void aNationalIdExpiringBeforeItWasIssuedIsRejected_butTheSameDayIsFine() {
        when(employeeRepository.existsById(5L)).thenReturn(true);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> service.saveIdentityInfo(5L,
            nationalId(LocalDate.of(2021, 6, 1), LocalDate.of(2021, 5, 31))));
        assertEquals("INVALID_NATIONAL_ID_EXPIRY", ex.getRuleCode());

        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));
        assertDoesNotThrow(() -> service.saveIdentityInfo(5L,
            nationalId(LocalDate.of(2021, 6, 1), LocalDate.of(2021, 6, 1))));
    }

    @Test
    void anExpiredNationalIdCanStillBeSaved_andIsNotExpiringSoon() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.empty());
        when(identityRepository.saveAndFlush(any(EmployeeIdentityInfo.class))).thenAnswer(i -> i.getArgument(0));

        IdentityInfoResponse r = service.saveIdentityInfo(5L, nationalId(null, LocalDate.of(2020, 1, 1)));

        assertEquals(LocalDate.of(2020, 1, 1), r.getNationalIdExpiryDate());
        assertFalse(r.getNationalIdExpiringSoon());
    }

    @Test
    void aNationalIdRunningOutWithinSixtyDaysIsFlagged_butDay61IsNot() {
        when(employeeRepository.existsById(5L)).thenReturn(true);
        when(accessGuard.canViewUnmasked(5L)).thenReturn(false);
        EmployeeIdentityInfo info = record();
        info.setNationalIdExpiryDate(LocalDate.now().plusDays(60));
        when(identityRepository.findByEmployeeId(5L)).thenReturn(Optional.of(info));
        assertTrue(service.getIdentityInfo(5L).getNationalIdExpiringSoon());

        info.setNationalIdExpiryDate(LocalDate.now().plusDays(61));
        assertFalse(service.getIdentityInfo(5L).getNationalIdExpiringSoon());
    }
}

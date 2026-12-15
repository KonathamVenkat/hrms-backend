package com.hrms.employee.service.impl;

import com.hrms.auth.security.EmployeeAccessGuard;
import com.hrms.common.enums.UserRole;
import com.hrms.common.exception.BusinessRuleException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.employee.entity.Employee;
import com.hrms.employee.service.impl.EmployeeLoginAccounts;
import com.hrms.employee.entity.EmployeePhoto;
import com.hrms.employee.mapper.EmployeeMapper;
import com.hrms.employee.repository.EmployeePhotoRepository;
import com.hrms.employee.repository.EmployeeRepository;
import org.springframework.security.access.AccessDeniedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Arrays;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmployeePhotoServiceImplTest {

    /** The smallest PNG that holds together: signature and the closing IEND chunk (uploads are now parsed). */
    private static final byte[] PNG  = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A,
                                        0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xAE, 0x42, 0x60, (byte) 0x82};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

    EmployeeRepository      employees = mock(EmployeeRepository.class);
    EmployeePhotoRepository photos    = mock(EmployeePhotoRepository.class);
    EmployeeMapper          mapper    = mock(EmployeeMapper.class);
    EmployeeLoginAccounts   accounts  = mock(EmployeeLoginAccounts.class);
    EmployeeAccessGuard     guard     = mock(EmployeeAccessGuard.class);
    com.hrms.auth.service.AuditTrail audit = mock(com.hrms.auth.service.AuditTrail.class);
    EmployeePhotoServiceImpl service;
    Employee employee;

    @BeforeEach
    void setUp() {
        service = new EmployeePhotoServiceImpl(employees, photos, mapper,
                new com.hrms.employee.config.UploadScanner(false, "localhost", 3310, 1000), accounts, guard, audit);
        employee = new Employee();
        when(employees.findByIdAndIsActive(5L, true)).thenReturn(Optional.of(employee));
        when(employees.save(any())).thenAnswer(i -> i.getArgument(0));
        when(photos.findById(5L)).thenReturn(Optional.empty());
    }

    @Test
    void hrManagerCannotChangeAnHrAdminsPhotoButAdminAndOwnerCan() {
        when(accounts.roleOf(5L)).thenReturn(Optional.of(UserRole.HR_ADMIN));
        var file = new MockMultipartFile("file", "me.png", "image/png", PNG);
        assertThrows(AccessDeniedException.class, () -> service.upload(5L, file));
        assertThrows(AccessDeniedException.class, () -> service.remove(5L));

        when(guard.isHrAdmin()).thenReturn(true);
        assertDoesNotThrow(() -> service.upload(5L, file));
        when(guard.isHrAdmin()).thenReturn(false);
        when(guard.currentEmployeeId()).thenReturn(5L);
        assertDoesNotThrow(() -> service.remove(5L));
    }

    @Test
    void detectsTheSupportedImageFormatsBySignature() {
        assertEquals("image/png", EmployeePhotoServiceImpl.detectType(PNG));
        assertEquals("image/jpeg", EmployeePhotoServiceImpl.detectType(JPEG));
        assertEquals("image/webp", EmployeePhotoServiceImpl.detectType(WEBP));
        assertNull(EmployeePhotoServiceImpl.detectType("<svg></svg>".getBytes()));
        assertNull(EmployeePhotoServiceImpl.detectType(new byte[0]));
    }

    @Test
    void storesThePhotoAndPointsTheEmployeeAtIt() {
        service.upload(5L, new MockMultipartFile("file", "me.png", "text/plain", PNG));

        ArgumentCaptor<EmployeePhoto> saved = ArgumentCaptor.forClass(EmployeePhoto.class);
        verify(photos).save(saved.capture());
        assertEquals("image/png", saved.getValue().getContentType()); // from the bytes, not the header
        assertArrayEquals(PNG, saved.getValue().getContent());
        assertTrue(employee.getProfilePhotoUrl().matches("/api/v1/employees/5/photo\\?v=\\d+"));
        verify(audit).record("EMPLOYEE_PHOTO_CHANGED", "EMPLOYEE_PHOTO", 5L, "employeeId=5");
    }

    @Test
    void storesThePhotoWithoutItsCameraData() {
        byte[] gps = "Exif\0\0GPS-12.34N".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        byte[] jpeg = new byte[4 + 2 + gps.length + 2];
        jpeg[0] = (byte) 0xFF; jpeg[1] = (byte) 0xD8; jpeg[2] = (byte) 0xFF; jpeg[3] = (byte) 0xE1;
        jpeg[4] = 0; jpeg[5] = (byte) (gps.length + 2);
        System.arraycopy(gps, 0, jpeg, 6, gps.length);
        jpeg[jpeg.length - 2] = (byte) 0xFF; jpeg[jpeg.length - 1] = (byte) 0xD9;

        service.upload(5L, new MockMultipartFile("file", "me.jpg", "image/jpeg", jpeg));

        ArgumentCaptor<EmployeePhoto> saved = ArgumentCaptor.forClass(EmployeePhoto.class);
        verify(photos).save(saved.capture());
        assertArrayEquals(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9}, saved.getValue().getContent());
    }

    @Test
    void aDamagedPhotoIsRefusedAndNeverStored() {
        byte[] cut = Arrays.copyOf(PNG, 12);
        var ex = assertThrows(BusinessRuleException.class,
            () -> service.upload(5L, new MockMultipartFile("file", "me.png", "image/png", cut)));
        assertEquals("PHOTO_DAMAGED", ex.getRuleCode());
        verify(photos, never()).save(any());
    }


    @Test
    void aPhotoTheScannerRejectsIsNeverStored() {
        var scanner = mock(com.hrms.employee.config.UploadScanner.class);
        doThrow(new BusinessRuleException("MALWARE_DETECTED", "infected")).when(scanner).assertClean(any());
        var scanning = new EmployeePhotoServiceImpl(employees, photos, mapper, scanner, accounts, guard, audit);

        var ex = assertThrows(BusinessRuleException.class,
            () -> scanning.upload(5L, new MockMultipartFile("file", "me.png", "image/png", PNG)));

        assertEquals("MALWARE_DETECTED", ex.getRuleCode());
        verify(photos, never()).save(any());
    }
    @Test
    void rejectsAFileThatIsNotAnAllowedImage() {
        var svg = new MockMultipartFile("file", "x.png", "image/png", "<svg></svg>".getBytes());
        var ex = assertThrows(BusinessRuleException.class, () -> service.upload(5L, svg));
        assertEquals("PHOTO_TYPE_NOT_ALLOWED", ex.getRuleCode());
        verify(photos, never()).save(any());
    }

    @Test
    void rejectsAPhotoOverTwoMegabytes() {
        byte[] big = Arrays.copyOf(PNG, (int) EmployeePhotoServiceImpl.MAX_BYTES + 1);
        var ex = assertThrows(BusinessRuleException.class,
            () -> service.upload(5L, new MockMultipartFile("file", "big.png", "image/png", big)));
        assertEquals("PHOTO_TOO_LARGE", ex.getRuleCode());
    }

    @Test
    void rejectsAnEmptyUpload() {
        var ex = assertThrows(BusinessRuleException.class,
            () -> service.upload(5L, new MockMultipartFile("file", "a.png", "image/png", new byte[0])));
        assertEquals("PHOTO_REQUIRED", ex.getRuleCode());
    }

    @Test
    void anUnknownOrDeactivatedEmployeeIsNotFound() {
        when(employees.findByIdAndIsActive(9L, true)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
            () -> service.upload(9L, new MockMultipartFile("file", "a.png", "image/png", PNG)));
    }

    @Test
    void removingDeletesTheImageAndClearsTheUrl() {
        employee.setProfilePhotoUrl("/api/v1/employees/5/photo");
        service.remove(5L);
        verify(photos).deleteById(5L);
        assertNull(employee.getProfilePhotoUrl());
        verify(audit).record("EMPLOYEE_PHOTO_REMOVED", "EMPLOYEE_PHOTO", 5L, "employeeId=5");
    }

    @Test
    void servingAnEmployeeWithoutAPhotoIsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> service.get(5L));
    }
}

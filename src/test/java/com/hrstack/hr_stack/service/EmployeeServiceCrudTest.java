package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeDocumentRepository;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.security.CurrentUserOrg;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("EmployeeService CRUD")
class EmployeeServiceCrudTest {

    private static final UUID EMP_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ORG_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String EMAIL = "user@example.com";
    private static final String ADMIN_EMAIL = "admin@example.com";

    @Mock private EmployeeRepository employeeRepository;
    @Mock private EmployeeDocumentRepository employeeDocumentRepository;
    @Mock private MinioStorageService minioStorageService;
    @Mock private InAppNotificationService inAppNotificationService;
    @Mock private NotificationService notificationService;
    @Mock private EmailVerificationService emailVerificationService;
    @Mock private CurrentUserOrg currentUserOrg;

    @InjectMocks
    private EmployeeService service;

    @BeforeEach
    void wireBuckets() {
        ReflectionTestUtils.setField(service, "tempBucket", "temp-bucket");
        ReflectionTestUtils.setField(service, "permanentBucket", "permanent-bucket");
    }

    @BeforeEach
    void loginAsAdminAndWireOrg() {
        Employee admin = new Employee();
        admin.setEmail(ADMIN_EMAIL);
        admin.setRole("ADMIN");
        admin.setOrganizationId(ORG_ID);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        ADMIN_EMAIL, null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

        lenient().when(employeeRepository.findByEmail(ADMIN_EMAIL))
                .thenReturn(Optional.of(admin));
        lenient().when(employeeRepository.findByEmailIgnoreCase(ADMIN_EMAIL))
                .thenReturn(Optional.of(admin));

        // TASK 080: EmployeeService now resolves the caller's org via CurrentUserOrg.
        lenient().when(currentUserOrg.requireOrgId()).thenReturn(ORG_ID);
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    // ---------- helpers ----------

    private static Employee employee(String role, String status) {
        Employee e = new Employee(EMP_ID, "testing", "Test", EMAIL,
                "9999999999", "Test@1234", role);
        e.setEmpId("HRStack_2025_IT_001");
        e.setStatus(status);
        e.setOrganizationId(ORG_ID);
        e.setCreatedOn(System.currentTimeMillis());
        e.setUpdatedOn(System.currentTimeMillis());
        return e;
    }

    private static void assertBadRequest(String expectedMessage, Executable call) {
        BadRequestException ex = assertThrows(BadRequestException.class, call);
        assertEquals(expectedMessage, ex.getMessage());
    }

    private static Page<Employee> emptyPage() {
        return new PageImpl<>(List.of());
    }

    // ============================================================
    // getAllEmployees / getAllAdmins
    // ============================================================
    @Nested
    @DisplayName("getAllEmployees / getAllAdmins")
    class Pagination {

        @Test
        @DisplayName("getAllEmployees rejects unknown status filter")
        void invalidStatus() {
            assertBadRequest("Invalid status filter.",
                    () -> service.getAllEmployees("", "BANANA", null, null, 0, 10));

            verifyNoInteractions(employeeRepository);
        }

        @Test
        @DisplayName("getAllEmployees rejects from > to")
        void fromAfterTo() {
            assertBadRequest("Start date cannot be after end date.",
                    () -> service.getAllEmployees("", "", 200L, 100L, 0, 10));

            verifyNoInteractions(employeeRepository);
        }

        @Test
        @DisplayName("getAllEmployees clamps page size to 50 and negative page to 0")
        void clampsPage() {
            when(employeeRepository.searchByRole(
                    any(UUID.class), anyString(), anyString(), anyLong(), anyLong(),
                    anyString(), any(Pageable.class)))
                    .thenReturn(emptyPage());

            service.getAllEmployees("", "", null, null, -3, 999);

            ArgumentCaptor<Pageable> pageCaptor = ArgumentCaptor.forClass(Pageable.class);
            verify(employeeRepository).searchByRole(
                    any(UUID.class), eq("EMPLOYEE"), eq(""), eq(0L), eq(Long.MAX_VALUE),
                    anyString(), pageCaptor.capture());
            assertEquals(0, pageCaptor.getValue().getPageNumber());
            assertEquals(50, pageCaptor.getValue().getPageSize());
        }

        @Test
        @DisplayName("getAllEmployees truncates search > 50 chars")
        void truncatesSearch() {
            when(employeeRepository.searchByRole(
                    any(UUID.class), anyString(), anyString(), anyLong(), anyLong(),
                    anyString(), any(Pageable.class)))
                    .thenReturn(emptyPage());

            String longSearch = "a".repeat(80);
            service.getAllEmployees(longSearch, "", null, null, 0, 10);

            ArgumentCaptor<String> patternCaptor = ArgumentCaptor.forClass(String.class);
            verify(employeeRepository).searchByRole(
                    any(UUID.class), eq("EMPLOYEE"), eq(""), eq(0L), eq(Long.MAX_VALUE),
                    patternCaptor.capture(), any(Pageable.class));
            assertEquals("%" + "a".repeat(50) + "%", patternCaptor.getValue());
        }

        @Test
        @DisplayName("getAllAdmins uses ADMIN role and skips status filter")
        void adminsUsesAdminRole() {
            when(employeeRepository.searchByRole(
                    any(UUID.class), anyString(), anyString(), anyLong(), anyLong(),
                    anyString(), any(Pageable.class)))
                    .thenReturn(emptyPage());

            service.getAllAdmins("", null, null, 0, 10);

            verify(employeeRepository).searchByRole(
                    any(UUID.class), eq("ADMIN"), eq(""), eq(0L), eq(Long.MAX_VALUE),
                    eq("%%"), any(Pageable.class));
        }

        @Test
        @DisplayName("status filter is uppercased and whitelisted")
        void statusFilterUppercased() {
            when(employeeRepository.searchByRole(
                    any(UUID.class), anyString(), anyString(), anyLong(), anyLong(),
                    anyString(), any(Pageable.class)))
                    .thenReturn(emptyPage());

            service.getAllEmployees("", "active", null, null, 0, 10);

            verify(employeeRepository).searchByRole(
                    any(UUID.class), eq("EMPLOYEE"), eq("ACTIVE"), eq(0L), eq(Long.MAX_VALUE),
                    anyString(), any(Pageable.class));
        }
    }

    // ============================================================
    // updateEmployee
    // ============================================================
    @Nested
    @DisplayName("updateEmployee")
    class UpdateEmployee {

        @Test
        @DisplayName("missing id -> ResourceNotFound")
        void notFound() {
            Employee patch = new Employee();
            when(employeeRepository.findById(EMP_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.updateEmployee(EMP_ID, patch));
        }

        @Test
        @DisplayName("updates only first/last/mobile and refreshes updatedOn")
        void updatesSafeFields() {
            Employee existing = employee("EMPLOYEE", "ACTIVE");
            long before = existing.getUpdatedOn();

            Employee patch = new Employee();
            patch.setFirstName("NewFirst");
            patch.setLastName("NewLast");
            patch.setMobile("1111111111");
            patch.setRole("ADMIN");
            patch.setPassword("Hacked@123");

            when(employeeRepository.findById(EMP_ID)).thenReturn(Optional.of(existing));
            when(employeeRepository.save(any(Employee.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            Employee saved = service.updateEmployee(EMP_ID, patch);

            assertEquals("NewFirst", saved.getFirstName());
            assertEquals("NewLast", saved.getLastName());
            assertEquals("1111111111", saved.getMobile());
            assertEquals("EMPLOYEE", saved.getRole());
            assertEquals("Test@1234", saved.getPassword());
            assertTrue(saved.getUpdatedOn() >= before);
        }
    }

    // ============================================================
    // deleteEmployee
    // ============================================================
    @Nested
    @DisplayName("deleteEmployee")
    class DeleteEmployee {

        @Test
        @DisplayName("missing id -> ResourceNotFound, no delete")
        void notFound() {
            when(employeeRepository.findById(EMP_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.deleteEmployee(EMP_ID));

            verify(employeeRepository, never()).deleteById(any());
        }

        @Test
        @DisplayName("existing id -> deletes")
        void success() {
            Employee existing = employee("EMPLOYEE", "ACTIVE");
            when(employeeRepository.findById(EMP_ID)).thenReturn(Optional.of(existing));

            service.deleteEmployee(EMP_ID);

            verify(employeeRepository).delete(existing);
        }
    }

    // ============================================================
    // generateEmpId
    // ============================================================
    @Nested
    @DisplayName("generateEmpId")
    class GenerateEmpId {

        @Test
        @DisplayName("starts at 001 when no employees exist")
        void firstEmployee() {
            when(employeeRepository.findAll()).thenReturn(List.of());

            String empId = service.generateEmpId();

            assertEquals("HRStack_" + Year.now().getValue() + "_IT_001", empId);
        }

        @Test
        @DisplayName("increments past highest existing sequence")
        void nextSequence() {
            String year = String.valueOf(Year.now().getValue());
            Employee e1 = new Employee();
            e1.setEmpId("HRStack_" + year + "_IT_005");
            Employee e2 = new Employee();
            e2.setEmpId("HRStack_" + year + "_IT_002");

            when(employeeRepository.findAll()).thenReturn(List.of(e1, e2));

            assertEquals("HRStack_" + year + "_IT_006", service.generateEmpId());
        }

        @Test
        @DisplayName("ignores non-matching ids")
        void ignoresJunk() {
            String year = String.valueOf(Year.now().getValue());
            Employee e1 = new Employee();
            e1.setEmpId("OTHER_PREFIX");
            Employee e2 = new Employee();
            e2.setEmpId("HRStack_" + year + "_IT_NOT_A_NUMBER");
            Employee e3 = new Employee();
            e3.setEmpId(null);

            when(employeeRepository.findAll()).thenReturn(List.of(e1, e2, e3));

            assertEquals("HRStack_" + year + "_IT_001", service.generateEmpId());
        }
    }
}
package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.exception.UnauthorizedAccessException;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.repository.DataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AuthServiceTest {

    private InMemoryUserRepository userRepo;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepo = new InMemoryUserRepository();
        authService = new AuthService(userRepo);
    }

    @Nested
    class InitializationTests {

        @Test
        void constructor_nullRepository_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> new AuthService(null));
        }

        @Test
        void constructor_emptyRepository_createsDefaultAdminWithUsr1001() {
            List<User> users = authService.getAllUsers();
            assertEquals(1, users.size());

            User admin = users.get(0);
            assertEquals("USR-1001", admin.getId());
            assertEquals("admin", admin.getUsername());
            assertEquals("admin123", admin.getPassword());
            assertEquals(Role.ADMIN, admin.getRole());
            assertTrue(admin.isActive());

            User loggedIn = authService.login("admin", "admin123");
            assertEquals("USR-1001", loggedIn.getId());
        }

        @Test
        void constructor_nonEmptyRepository_doesNotDuplicateDefaultAdmin() {
            InMemoryUserRepository seededRepo = new InMemoryUserRepository();
            seededRepo.save(new User("USR-1001", "customAdmin", "secret", "Custom Admin", Role.ADMIN));

            AuthService service = new AuthService(seededRepo);
            assertEquals(1, service.getAllUsers().size());
            assertEquals("customAdmin", service.getAllUsers().get(0).getUsername());
        }
    }

    @Nested
    class LoginAndLogoutTests {

        @Test
        void login_validCredentials_setsCurrentUser() {
            User user = authService.login("admin", "admin123");
            assertNotNull(user);
            assertEquals("admin", user.getUsername());
            assertEquals(user, authService.getCurrentUser());
            assertTrue(authService.isLoggedIn());
        }

        @Test
        void login_caseInsensitiveAndTrimmedUsername_succeeds() {
            User user = authService.login("  AdMiN  ", "admin123");
            assertEquals("USR-1001", user.getId());
            assertTrue(authService.isLoggedIn());
        }

        @Test
        void login_nonExistentUsername_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class,
                    () -> authService.login("unknown", "admin123"));
            assertNull(authService.getCurrentUser());
        }

        @Test
        void login_wrongPassword_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class,
                    () -> authService.login("admin", "wrongpass"));
            assertNull(authService.getCurrentUser());
            assertFalse(authService.isLoggedIn());
        }

        @Test
        void login_blankOrNullInputs_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> authService.login(null, "admin123"));
            assertThrows(InvalidOperationException.class, () -> authService.login("   ", "admin123"));
            assertThrows(InvalidOperationException.class, () -> authService.login("admin", null));
            assertThrows(InvalidOperationException.class, () -> authService.login("admin", "  "));
        }

        @Test
        void login_deactivatedUser_throwsInvalidOperationException() {
            User recep = new User(null, "sara", "pass123", "Sara Ali", Role.RECEPTIONIST);
            authService.login("admin", "admin123");
            User created = authService.createUser(recep);
            authService.deactivateUser(created.getId());
            authService.logout();

            InvalidOperationException ex = assertThrows(InvalidOperationException.class,
                    () -> authService.login("sara", "pass123"));
            assertTrue(ex.getMessage().toLowerCase().contains("deactivated"));
            assertNull(authService.getCurrentUser());
        }

        @Test
        void logout_clearsCurrentUserAndIsSafeWhenLoggedOut() {
            authService.logout();
            assertNull(authService.getCurrentUser());

            authService.login("admin", "admin123");
            assertTrue(authService.isLoggedIn());

            authService.logout();
            assertNull(authService.getCurrentUser());
            assertFalse(authService.isLoggedIn());
        }
    }

    @Nested
    class AuthorizationTests {

        @Test
        void requireRole_notLoggedIn_throwsUnauthorizedAccessException() {
            assertThrows(UnauthorizedAccessException.class,
                    () -> authService.requireRole(Role.ADMIN));
        }

        @Test
        void requireRole_matchingRole_succeeds() {
            authService.login("admin", "admin123");
            assertDoesNotThrow(() -> authService.requireRole(Role.RECEPTIONIST, Role.ADMIN));
        }

        @Test
        void requireRole_unauthorizedRole_throwsUnauthorizedAccessException() {
            authService.login("admin", "admin123");
            User recep = new User(null, "mona", "pass", "Mona Hassan", Role.RECEPTIONIST);
            authService.createUser(recep);
            authService.logout();

            authService.login("mona", "pass");
            assertThrows(UnauthorizedAccessException.class,
                    () -> authService.requireRole(Role.ADMIN, Role.DOCTOR));
        }

        @Test
        void requireRole_emptyAllowedRoles_throwsUnauthorizedAccessException() {
            authService.login("admin", "admin123");
            assertThrows(UnauthorizedAccessException.class,
                    () -> authService.requireRole());
        }
    }

    @Nested
    class UserCreationTests {

        @Test
        void createUser_asAdmin_generatesSequentialIdAndForcesActiveTrue() {
            authService.login("admin", "admin123");

            // Constructed with no-arg constructor where active defaults to false
            User doctor = new User();
            doctor.setUsername("dr.ahmed");
            doctor.setPassword("doc123");
            doctor.setFullName("Dr. Ahmed");
            doctor.setRole(Role.DOCTOR);

            User created = authService.createUser(doctor);
            assertEquals("USR-1002", created.getId());
            assertTrue(created.isActive());
            assertEquals(2, authService.getAllUsers().size());

            User pharmacist = new User(null, "ph.omar", "ph123", "Omar", Role.PHARMACIST);
            User secondCreated = authService.createUser(pharmacist);
            assertEquals("USR-1003", secondCreated.getId());
        }

        @Test
        void createUser_withoutLoginOrAsNonAdmin_throwsUnauthorizedAccessException() {
            User newUser = new User(null, "test", "pass", "Test User", Role.ACCOUNTANT);
            assertThrows(UnauthorizedAccessException.class, () -> authService.createUser(newUser));

            authService.login("admin", "admin123");
            authService.createUser(newUser);
            authService.logout();

            authService.login("test", "pass");
            User another = new User(null, "another", "pass", "Another", Role.RECEPTIONIST);
            assertThrows(UnauthorizedAccessException.class, () -> authService.createUser(another));
        }

        @Test
        void createUser_duplicateUsernameCaseInsensitive_throwsInvalidOperationException() {
            authService.login("admin", "admin123");
            authService.createUser(new User(null, "Nour", "pass1", "Nour Samir", Role.RECEPTIONIST));

            User duplicate = new User(null, "  nOuR ", "pass2", "Nour 2", Role.ACCOUNTANT);
            assertThrows(InvalidOperationException.class, () -> authService.createUser(duplicate));
        }

        @Test
        void createUser_invalidFields_throwsInvalidOperationException() {
            authService.login("admin", "admin123");

            assertThrows(InvalidOperationException.class, () -> authService.createUser(null));
            assertThrows(InvalidOperationException.class,
                    () -> authService.createUser(new User(null, "", "pass", "Name", Role.DOCTOR)));
            assertThrows(InvalidOperationException.class,
                    () -> authService.createUser(new User(null, "user1", "  ", "Name", Role.DOCTOR)));
            assertThrows(InvalidOperationException.class,
                    () -> authService.createUser(new User(null, "user1", "pass", null, Role.DOCTOR)));
            assertThrows(InvalidOperationException.class,
                    () -> authService.createUser(new User(null, "user1", "pass", "Name", null)));
        }

        @Test
        void createUser_duplicateExplicitId_throwsInvalidOperationException() {
            authService.login("admin", "admin123");
            User duplicateIdUser = new User("USR-1001", "admin2", "pass", "Admin 2", Role.ADMIN);
            assertThrows(InvalidOperationException.class, () -> authService.createUser(duplicateIdUser));
        }
    }

    @Nested
    class ActivationTests {

        @Test
        void deactivateAndActivateUser_asAdmin_updatesStatus() {
            authService.login("admin", "admin123");
            User created = authService.createUser(
                    new User(null, "acc1", "pass", "Accountant 1", Role.ACCOUNTANT)
            );

            User deactivated = authService.deactivateUser(created.getId());
            assertFalse(deactivated.isActive());

            User reactivated = authService.activateUser(created.getId());
            assertTrue(reactivated.isActive());
        }

        @Test
        void deactivateUser_adminDeactivatingSelf_throwsInvalidOperationException() {
            authService.login("admin", "admin123");
            assertThrows(InvalidOperationException.class,
                    () -> authService.deactivateUser("USR-1001"));
        }

        @Test
        void deactivateUser_nonExistentOrAlreadyDeactivated_throwsInvalidOperationException() {
            authService.login("admin", "admin123");
            assertThrows(InvalidOperationException.class,
                    () -> authService.deactivateUser("USR-9999"));

            User created = authService.createUser(
                    new User(null, "doc2", "pass", "Doc 2", Role.DOCTOR)
            );
            authService.deactivateUser(created.getId());
            assertThrows(InvalidOperationException.class,
                    () -> authService.deactivateUser(created.getId()));
        }

        @Test
        void deactivateUser_asNonAdmin_throwsUnauthorizedAccessException() {
            authService.login("admin", "admin123");
            User doc = authService.createUser(new User(null, "doc1", "pass", "Doc 1", Role.DOCTOR));
            authService.createUser(new User(null, "rec1", "pass", "Rec 1", Role.RECEPTIONIST));
            authService.logout();

            authService.login("rec1", "pass");
            assertThrows(UnauthorizedAccessException.class,
                    () -> authService.deactivateUser(doc.getId()));
        }
    }

    private static class InMemoryUserRepository implements DataRepository<User> {
        private final Map<String, User> store = new LinkedHashMap<>();

        @Override
        public void save(User entity) {
            store.put(entity.getId(), entity);
        }

        @Override
        public Optional<User> findById(String id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<User> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public boolean deleteById(String id) {
            return store.remove(id) != null;
        }
    }
}

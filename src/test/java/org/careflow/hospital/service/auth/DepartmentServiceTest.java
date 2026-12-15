package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Department;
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

class DepartmentServiceTest {

    private InMemoryDepartmentRepository departmentRepo;
    private DepartmentService departmentService;

    @BeforeEach
    void setUp() {
        departmentRepo = new InMemoryDepartmentRepository();
        departmentService = new DepartmentService(departmentRepo);
    }

    @Nested
    class InitializationTests {

        @Test
        void constructor_nullRepository_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> new DepartmentService(null));
        }
    }

    @Nested
    class AddDepartmentTests {

        @Test
        void addDepartment_validInputs_generatesSequentialIdsAndTrimsFields() {
            Department first = departmentService.addDepartment("  Cardiology  ", "  Heart & vascular care  ");
            assertEquals("DEPT-1001", first.getId());
            assertEquals("Cardiology", first.getName());
            assertEquals("Heart & vascular care", first.getDescription());

            Department second = departmentService.addDepartment("Pediatrics", null);
            assertEquals("DEPT-1002", second.getId());
            assertEquals("Pediatrics", second.getName());
            assertEquals("", second.getDescription());
        }

        @Test
        void addDepartment_nullOrBlankName_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class,
                    () -> departmentService.addDepartment(null, "Desc"));
            assertThrows(InvalidOperationException.class,
                    () -> departmentService.addDepartment("", "Desc"));
            assertThrows(InvalidOperationException.class,
                    () -> departmentService.addDepartment("   ", "Desc"));
        }

        @Test
        void addDepartment_duplicateNameCaseInsensitiveAndTrimmed_throwsInvalidOperationException() {
            departmentService.addDepartment("Cardiology", "Heart care");

            assertThrows(InvalidOperationException.class,
                    () -> departmentService.addDepartment("Cardiology", "Duplicate"));
            assertThrows(InvalidOperationException.class,
                    () -> departmentService.addDepartment("  cArDiOlOgY  ", "Duplicate"));
        }
    }

    @Nested
    class GetDepartmentTests {

        @Test
        void getAllDepartments_returnsAllSavedDepartments() {
            assertTrue(departmentService.getAllDepartments().isEmpty());

            departmentService.addDepartment("Cardiology", "Heart");
            departmentService.addDepartment("Dermatology", "Skin");

            List<Department> all = departmentService.getAllDepartments();
            assertEquals(2, all.size());
        }

        @Test
        void getDepartmentById_existingId_returnsDepartment() {
            Department created = departmentService.addDepartment("Neurology", "Brain & nerves");

            Department found = departmentService.getDepartmentById("  " + created.getId() + "  ");
            assertEquals("DEPT-1001", found.getId());
            assertEquals("Neurology", found.getName());
            assertTrue(departmentService.departmentExists(created.getId()));
        }

        @Test
        void getDepartmentById_missingOrBlankId_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> departmentService.getDepartmentById(null));
            assertThrows(InvalidOperationException.class, () -> departmentService.getDepartmentById("  "));
            assertThrows(InvalidOperationException.class, () -> departmentService.getDepartmentById("DEPT-9999"));
            assertFalse(departmentService.departmentExists("DEPT-9999"));
            assertFalse(departmentService.departmentExists(null));
        }
    }

    @Nested
    class UpdateDepartmentTests {

        @Test
        void updateDepartment_validChanges_updatesAndPersists() {
            Department dept = departmentService.addDepartment("Orthopedics", "Bones");

            Department updated = departmentService.updateDepartment(
                    dept.getId(), "  Orthopedic Surgery  ", "  Bones and joints  "
            );

            assertEquals("DEPT-1001", updated.getId());
            assertEquals("Orthopedic Surgery", updated.getName());
            assertEquals("Bones and joints", updated.getDescription());
            assertEquals("Orthopedic Surgery", departmentService.getDepartmentById(dept.getId()).getName());
        }

        @Test
        void updateDepartment_sameDepartmentNameCaseChangeOrDescriptionOnly_succeeds() {
            Department dept = departmentService.addDepartment("cardiology", "Old desc");

            Department updated = departmentService.updateDepartment(dept.getId(), "Cardiology", "New desc");
            assertEquals("Cardiology", updated.getName());
            assertEquals("New desc", updated.getDescription());
        }

        @Test
        void updateDepartment_duplicateNameOfAnotherDepartment_throwsInvalidOperationException() {
            departmentService.addDepartment("Cardiology", "Heart");
            Department second = departmentService.addDepartment("Pediatrics", "Children");

            assertThrows(InvalidOperationException.class,
                    () -> departmentService.updateDepartment(second.getId(), "  CARDIOLOGY ", "Conflict"));
        }

        @Test
        void updateDepartment_missingDepartmentOrBlankName_throwsInvalidOperationException() {
            Department dept = departmentService.addDepartment("Dentistry", "Teeth");

            assertThrows(InvalidOperationException.class,
                    () -> departmentService.updateDepartment("DEPT-9999", "New Name", "Desc"));
            assertThrows(InvalidOperationException.class,
                    () -> departmentService.updateDepartment(dept.getId(), null, "Desc"));
            assertThrows(InvalidOperationException.class,
                    () -> departmentService.updateDepartment(dept.getId(), "   ", "Desc"));
        }
    }

    @Nested
    class DeleteDepartmentTests {

        @Test
        void deleteDepartment_existingId_removesDepartment() {
            Department dept = departmentService.addDepartment("General Medicine", "Primary care");
            assertEquals(1, departmentService.getAllDepartments().size());

            departmentService.deleteDepartment(dept.getId());

            assertTrue(departmentService.getAllDepartments().isEmpty());
            assertFalse(departmentService.departmentExists(dept.getId()));
            assertThrows(InvalidOperationException.class,
                    () -> departmentService.getDepartmentById(dept.getId()));
        }

        @Test
        void deleteDepartment_blankOrNonExistentId_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> departmentService.deleteDepartment(null));
            assertThrows(InvalidOperationException.class, () -> departmentService.deleteDepartment("  "));
            assertThrows(InvalidOperationException.class, () -> departmentService.deleteDepartment("DEPT-9999"));
        }
    }

    private static class InMemoryDepartmentRepository implements DataRepository<Department> {
        private final Map<String, Department> store = new LinkedHashMap<>();

        @Override
        public void save(Department entity) {
            store.put(entity.getId(), entity);
        }

        @Override
        public Optional<Department> findById(String id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<Department> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public boolean deleteById(String id) {
            return store.remove(id) != null;
        }
    }
}

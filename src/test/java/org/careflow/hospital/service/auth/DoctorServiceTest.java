package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Identifiable;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.repository.DataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DoctorServiceTest {

    private InMemoryRepository<Doctor> doctorRepo;
    private InMemoryRepository<Department> departmentRepo;
    private InMemoryRepository<User> userRepo;
    private DepartmentService departmentService;
    private DoctorService doctorService;

    private Department cardiology;
    private Department pediatrics;
    private User docUser1;
    private User docUser2;

    @BeforeEach
    void setUp() {
        doctorRepo = new InMemoryRepository<>();
        departmentRepo = new InMemoryRepository<>();
        userRepo = new InMemoryRepository<>();

        departmentService = new DepartmentService(departmentRepo);
        doctorService = new DoctorService(doctorRepo, departmentService, userRepo);

        cardiology = departmentService.addDepartment("Cardiology", "Heart care");
        pediatrics = departmentService.addDepartment("Pediatrics", "Child care");

        docUser1 = new User("USR-1002", "dr.ahmed", "pass", "Dr. Ahmed", Role.DOCTOR);
        docUser2 = new User("USR-1003", "dr.sara", "pass", "Dr. Sara", Role.DOCTOR);
        userRepo.save(docUser1);
        userRepo.save(docUser2);
    }

    private Doctor buildValidDoctor(String userId, String departmentId) {
        return new Doctor(
                null,
                userId,
                "Dr. Ahmed Ali",
                "01012345678",
                departmentId,
                "Cardiologist",
                EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                LocalTime.of(9, 0),
                LocalTime.of(11, 0),
                30,
                500.0
        );
    }

    @Nested
    class InitializationTests {

        @Test
        void constructor_nullDependencies_throwInvalidOperationException() {
            assertThrows(InvalidOperationException.class,
                    () -> new DoctorService(null, departmentService, userRepo));
            assertThrows(InvalidOperationException.class,
                    () -> new DoctorService(doctorRepo, null, userRepo));
            assertThrows(InvalidOperationException.class,
                    () -> new DoctorService(doctorRepo, departmentService, null));
        }
    }

    @Nested
    class AddAndUpdateDoctorTests {

        @Test
        void addDoctor_validDoctor_generatesSequentialIdAndForcesActiveTrue() {
            Doctor noArgDoctor = new Doctor();
            noArgDoctor.setUserId(docUser1.getId());
            noArgDoctor.setFullName("  Dr. Ahmed Ali  ");
            noArgDoctor.setPhone(" 01012345678 ");
            noArgDoctor.setDepartmentId(cardiology.getId());
            noArgDoctor.setSpecialty(" Cardiologist ");
            noArgDoctor.setWorkingDays(EnumSet.of(DayOfWeek.MONDAY));
            noArgDoctor.setShiftStart(LocalTime.of(9, 0));
            noArgDoctor.setShiftEnd(LocalTime.of(12, 0));
            noArgDoctor.setSlotDurationMinutes(30);
            noArgDoctor.setConsultationFee(500.0);

            Doctor first = doctorService.addDoctor(noArgDoctor);
            assertEquals("DOC-1001", first.getId());
            assertTrue(first.isActive());
            assertEquals("Dr. Ahmed Ali", first.getFullName());

            Doctor second = doctorService.addDoctor(buildValidDoctor(docUser2.getId(), pediatrics.getId()));
            assertEquals("DOC-1002", second.getId());
        }

        @Test
        void addDoctor_invalidScheduleOrFee_throwsInvalidOperationException() {
            Doctor equalTimes = buildValidDoctor(docUser1.getId(), cardiology.getId());
            equalTimes.setShiftEnd(LocalTime.of(9, 0));
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(equalTimes));

            Doctor reversedTimes = buildValidDoctor(docUser1.getId(), cardiology.getId());
            reversedTimes.setShiftEnd(LocalTime.of(8, 30));
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(reversedTimes));

            Doctor zeroSlot = buildValidDoctor(docUser1.getId(), cardiology.getId());
            zeroSlot.setSlotDurationMinutes(0);
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(zeroSlot));

            Doctor negativeFee = buildValidDoctor(docUser1.getId(), cardiology.getId());
            negativeFee.setConsultationFee(-10.0);
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(negativeFee));

            Doctor noDays = buildValidDoctor(docUser1.getId(), cardiology.getId());
            noDays.setWorkingDays(Set.of());
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(noDays));
        }

        @Test
        void addDoctor_missingFields_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(null));

            Doctor blankName = buildValidDoctor(docUser1.getId(), cardiology.getId());
            blankName.setFullName("  ");
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(blankName));

            Doctor blankPhone = buildValidDoctor(docUser1.getId(), cardiology.getId());
            blankPhone.setPhone(null);
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(blankPhone));

            Doctor blankSpecialty = buildValidDoctor(docUser1.getId(), cardiology.getId());
            blankSpecialty.setSpecialty("");
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(blankSpecialty));
        }

        @Test
        void addDoctor_invalidDepartmentOrUser_throwsInvalidOperationException() {
            Doctor badDept = buildValidDoctor(docUser1.getId(), "DEPT-9999");
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(badDept));

            Doctor missingUser = buildValidDoctor("USR-9999", cardiology.getId());
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(missingUser));

            User recepUser = new User("USR-1004", "rec1", "pass", "Receptionist", Role.RECEPTIONIST);
            userRepo.save(recepUser);
            Doctor nonDoctorRole = buildValidDoctor(recepUser.getId(), cardiology.getId());
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(nonDoctorRole));

            User inactiveDocUser = new User("USR-1005", "dr.old", "pass", "Old Doc", Role.DOCTOR);
            inactiveDocUser.setActive(false);
            userRepo.save(inactiveDocUser);
            Doctor inactiveUserDoc = buildValidDoctor(inactiveDocUser.getId(), cardiology.getId());
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(inactiveUserDoc));

            doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));
            Doctor duplicateUserLink = buildValidDoctor(docUser1.getId(), pediatrics.getId());
            assertThrows(InvalidOperationException.class, () -> doctorService.addDoctor(duplicateUserLink));
        }

        @Test
        void updateDoctor_preservesExistingActiveStateAndUpdatesFields() {
            Doctor created = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));

            // Construct update payload with no-arg constructor (active defaults to false)
            Doctor updatePayload = new Doctor();
            updatePayload.setId(created.getId());
            updatePayload.setUserId(docUser1.getId());
            updatePayload.setFullName("Dr. Ahmed Updated");
            updatePayload.setPhone("01099999999");
            updatePayload.setDepartmentId(pediatrics.getId());
            updatePayload.setSpecialty("Senior Pediatrician");
            updatePayload.setWorkingDays(EnumSet.of(DayOfWeek.TUESDAY));
            updatePayload.setShiftStart(LocalTime.of(10, 0));
            updatePayload.setShiftEnd(LocalTime.of(14, 0));
            updatePayload.setSlotDurationMinutes(20);
            updatePayload.setConsultationFee(650.0);

            doctorService.updateDoctor(updatePayload);

            Doctor fetched = doctorService.getDoctorById(created.getId());
            assertTrue(fetched.isActive());
            assertEquals("Dr. Ahmed Updated", fetched.getFullName());
            assertEquals(pediatrics.getId(), fetched.getDepartmentId());
            assertEquals(650.0, fetched.getConsultationFee());
        }

        @Test
        void updateDoctor_deactivatedDoctorRemainsDeactivated() {
            Doctor created = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));
            doctorService.deactivateDoctor(created.getId());

            Doctor updatePayload = buildValidDoctor(docUser1.getId(), cardiology.getId());
            updatePayload.setId(created.getId());
            updatePayload.setActive(true); // Should be ignored; state changes only via activateDoctor

            doctorService.updateDoctor(updatePayload);
            assertFalse(doctorService.getDoctorById(created.getId()).isActive());
        }

        @Test
        void updateDoctor_nonExistentOrConflictingUserId_throwsInvalidOperationException() {
            Doctor missing = buildValidDoctor(docUser1.getId(), cardiology.getId());
            missing.setId("DOC-9999");
            assertThrows(InvalidOperationException.class, () -> doctorService.updateDoctor(missing));

            Doctor first = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));
            doctorService.addDoctor(buildValidDoctor(docUser2.getId(), pediatrics.getId()));

            Doctor conflicting = buildValidDoctor(docUser2.getId(), cardiology.getId());
            conflicting.setId(first.getId());
            assertThrows(InvalidOperationException.class, () -> doctorService.updateDoctor(conflicting));
        }
    }

    @Nested
    class QueryAndActivationTests {

        @Test
        void getDoctorsByDepartment_returnsOnlyActiveDoctorsInDepartment() {
            Doctor doc1 = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));
            Doctor doc2 = doctorService.addDoctor(buildValidDoctor(docUser2.getId(), cardiology.getId()));

            assertEquals(2, doctorService.getDoctorsByDepartment(cardiology.getId()).size());

            doctorService.deactivateDoctor(doc2.getId());
            List<Doctor> activeInCardio = doctorService.getDoctorsByDepartment(cardiology.getId());
            assertEquals(1, activeInCardio.size());
            assertEquals(doc1.getId(), activeInCardio.get(0).getId());
            assertEquals(2, doctorService.getAllDoctors().size());
        }

        @Test
        void activateAndDeactivateDoctor_invalidTransitions_throwInvalidOperationException() {
            Doctor doc = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));

            assertThrows(InvalidOperationException.class, () -> doctorService.activateDoctor(doc.getId()));

            doctorService.deactivateDoctor(doc.getId());
            assertFalse(doctorService.getDoctorById(doc.getId()).isActive());
            assertThrows(InvalidOperationException.class, () -> doctorService.deactivateDoctor(doc.getId()));

            doctorService.activateDoctor(doc.getId());
            assertTrue(doctorService.getDoctorById(doc.getId()).isActive());
        }

        @Test
        void getDoctorByUserId_returnsDoctorOrThrowsWhenMissing() {
            Doctor created = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));

            Doctor found = doctorService.getDoctorByUserId(docUser1.getId());
            assertEquals(created.getId(), found.getId());

            assertThrows(InvalidOperationException.class, () -> doctorService.getDoctorByUserId("USR-9999"));
            assertThrows(InvalidOperationException.class, () -> doctorService.getDoctorByUserId("  "));
        }
    }

    @Nested
    class GenerateDailySlotsTests {

        @Test
        void generateDailySlots_workingDay_returnsExpectedSlots() {
            Doctor doc = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));
            // 2026-12-14 is a Monday
            LocalDate monday = LocalDate.of(2026, 12, 14);

            List<LocalTime> slots = doctorService.generateDailySlots(doc.getId(), monday);
            assertEquals(List.of(
                    LocalTime.of(9, 0),
                    LocalTime.of(9, 30),
                    LocalTime.of(10, 0),
                    LocalTime.of(10, 30)
            ), slots);
        }

        @Test
        void generateDailySlots_unevenShiftDuration_excludesSlotExceedingShiftEnd() {
            Doctor doc = buildValidDoctor(docUser1.getId(), cardiology.getId());
            doc.setShiftStart(LocalTime.of(9, 0));
            doc.setShiftEnd(LocalTime.of(10, 20));
            doc.setSlotDurationMinutes(30);
            Doctor created = doctorService.addDoctor(doc);

            LocalDate monday = LocalDate.of(2026, 12, 14);
            List<LocalTime> slots = doctorService.generateDailySlots(created.getId(), monday);

            // 10:00 + 30 min = 10:30 > 10:20, so 10:00 must be excluded
            assertEquals(List.of(LocalTime.of(9, 0), LocalTime.of(9, 30)), slots);
        }

        @Test
        void generateDailySlots_nonWorkingDayOrInactiveDoctor_returnsEmptyList() {
            Doctor doc = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));
            // 2026-12-15 is a Tuesday (doctor works Mon & Wed)
            LocalDate tuesday = LocalDate.of(2026, 12, 15);
            assertTrue(doctorService.generateDailySlots(doc.getId(), tuesday).isEmpty());

            doctorService.deactivateDoctor(doc.getId());
            LocalDate monday = LocalDate.of(2026, 12, 14);
            assertTrue(doctorService.generateDailySlots(doc.getId(), monday).isEmpty());
        }

        @Test
        void generateDailySlots_nullDateOrMissingDoctor_throwsInvalidOperationException() {
            Doctor doc = doctorService.addDoctor(buildValidDoctor(docUser1.getId(), cardiology.getId()));
            assertThrows(InvalidOperationException.class,
                    () -> doctorService.generateDailySlots(doc.getId(), null));
            assertThrows(InvalidOperationException.class,
                    () -> doctorService.generateDailySlots("DOC-9999", LocalDate.of(2026, 12, 14)));
        }
    }

    private static class InMemoryRepository<T extends Identifiable> implements DataRepository<T> {
        private final Map<String, T> store = new LinkedHashMap<>();

        @Override
        public void save(T entity) {
            store.put(entity.getId(), entity);
        }

        @Override
        public Optional<T> findById(String id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<T> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public boolean deleteById(String id) {
            return store.remove(id) != null;
        }
    }
}

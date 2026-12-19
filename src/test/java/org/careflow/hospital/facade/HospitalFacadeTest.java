package org.careflow.hospital.facade;

import org.careflow.hospital.AppContext;
import org.careflow.hospital.exception.DataPersistenceException;
import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.exception.InvalidStateTransitionException;
import org.careflow.hospital.exception.UnauthorizedAccessException;
import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Identifiable;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.InvoiceStatus;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.model.PrescriptionStatus;
import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.model.QueueStatus;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.model.VitalSigns;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.repository.FileRepository;
import org.careflow.hospital.service.auth.ActivityLogService;
import org.careflow.hospital.service.auth.AuthService;
import org.careflow.hospital.service.auth.DepartmentService;
import org.careflow.hospital.service.auth.DoctorService;
import org.careflow.hospital.service.clinical.ClinicalService;
import org.careflow.hospital.service.clinical.ConsultationBuilder;
import org.careflow.hospital.service.finance.BillingService;
import org.careflow.hospital.service.finance.PharmacyService;
import org.careflow.hospital.service.finance.ReportService;
import org.careflow.hospital.service.finance.decorator.DiscountDecorator;
import org.careflow.hospital.service.reception.AppointmentService;
import org.careflow.hospital.service.reception.PatientService;
import org.careflow.hospital.service.reception.QueueService;
import org.careflow.hospital.service.reception.strategy.FifoQueueStrategy;
import org.careflow.hospital.service.reception.strategy.PriorityQueueStrategy;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class HospitalFacadeTest {

    private static LocalDate tomorrow() {
        return LocalDate.now().plusDays(1);
    }

    private static Doctor buildDoctorTemplate(String fullName, String departmentId, double fee) {
        return new Doctor(
                null,
                null,
                fullName,
                "01012345678",
                departmentId,
                "Cardiologist",
                EnumSet.allOf(DayOfWeek.class),
                LocalTime.of(9, 0),
                LocalTime.of(17, 0),
                30,
                fee
        );
    }

    private static Patient buildPatient(String name, String phone) {
        return new Patient(
                null,
                name,
                phone,
                "123 Corniche St, Alexandria",
                LocalDate.of(1995, 5, 14),
                "01099998888",
                "Penicillin"
        );
    }

    @Nested
    class EndToEndLifecycleTests {

        @Test
        void fullPatientLifecycle_andFreshAppContextReloadFromJson(@TempDir Path tempDir) {
            AppContext context = AppContext.create(tempDir);
            HospitalFacade facade = context.getFacade();

            // 1. Admin logs in, creates staff accounts, department, doctor+account, and medications
            User admin = facade.login("admin", "admin123");
            assertEquals(Role.ADMIN, admin.getRole());

            facade.getAuthService().createUser(new User(null, "rec1", "pass", "Sara Reception", Role.RECEPTIONIST));
            facade.getAuthService().createUser(new User(null, "ph1", "pass", "Omar Pharma", Role.PHARMACIST));
            facade.getAuthService().createUser(new User(null, "acc1", "pass", "Nour Finance", Role.ACCOUNTANT));

            Department cardiology = facade.getDepartmentService().addDepartment("Cardiology", "Heart care");
            Doctor drAhmed = facade.createDoctorWithAccount(
                    new User(null, "dr.ahmed", "docpass", "Dr. Ahmed Ali", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Ahmed Ali", cardiology.getId(), 500.0)
            );
            assertEquals("DOC-1001", drAhmed.getId());

            Medication panadol = facade.getPharmacyService().addOrRestockMedication(
                    new Medication(null, "Panadol", "Analgesic", 12, 10, 25.0));
            Medication aspirin = facade.getPharmacyService().addOrRestockMedication(
                    new Medication(null, "Aspirin", "Cardio", 20, 5, 15.0));
            assertEquals("MED-1001", panadol.getId());
            assertEquals("MED-1002", aspirin.getId());
            facade.logout();

            // 2. Receptionist registers patient, books appointment, checks in, and calls next
            facade.login("rec1", "pass");
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Ali Hassan", "01011112222"));
            LocalDate visitDate = LocalDate.now();
            Appointment appointment = facade.getAppointmentService().bookAppointment(
                    patient.getId(), drAhmed.getId(), tomorrow(), LocalTime.of(10, 0), "Chest check");
            appointment.setDate(visitDate);
            assertEquals(AppointmentStatus.BOOKED, appointment.getStatus());

            QueueEntry queueEntry = facade.checkInAppointment(appointment.getId(), PriorityLevel.URGENT);
            assertEquals(QueueStatus.WAITING, queueEntry.getStatus());
            assertEquals("A-001", queueEntry.getToken());
            assertEquals(AppointmentStatus.CHECKED_IN,
                    facade.getAppointmentService().getAppointmentById(appointment.getId()).getStatus());

            QueueEntry called = facade.getQueueService().callNextPatient(drAhmed.getId());
            assertEquals(queueEntry.getId(), called.getId());
            assertEquals(QueueStatus.CALLED, called.getStatus());
            facade.logout();

            // 3. Doctor starts and completes consultation with vitals, lab tests, and prescription
            facade.login("dr.ahmed", "docpass");
            Appointment inProgress = facade.startConsultation(appointment.getId());
            assertEquals(AppointmentStatus.IN_PROGRESS, inProgress.getStatus());
            assertEquals(QueueStatus.IN_CONSULTATION,
                    facade.getQueueService().getQueueEntryById(queueEntry.getId()).getStatus());

            ConsultationBuilder builder = new ConsultationBuilder(appointment.getId(), patient.getId(), drAhmed.getId())
                    .withSymptoms("Mild chest tightness")
                    .withVitalSigns(new VitalSigns("125/80", 76, 36.8, 99))
                    .withDiagnosis("Mild stress-related palpitations")
                    .withNotes("Follow up in 2 weeks")
                    .withRequestedTests(List.of("ECG", "CBC"));

            List<PrescriptionItem> rxItems = List.of(
                    new PrescriptionItem(panadol.getId(), panadol.getName(), "500mg", "2x daily", 5, 4, "After meals"),
                    new PrescriptionItem(aspirin.getId(), aspirin.getName(), "81mg", "1x daily", 10, 2, "Morning")
            );
            Map<String, Double> labPrices = Map.of("ECG", 250.0, "CBC", 150.0);

            Consultation consultation = facade.completeConsultation(appointment.getId(), builder, rxItems, labPrices);
            assertNotNull(consultation.getId());
            assertNotNull(consultation.getPrescriptionId());
            assertEquals(AppointmentStatus.COMPLETED,
                    facade.getAppointmentService().getAppointmentById(appointment.getId()).getStatus());
            assertEquals(QueueStatus.COMPLETED,
                    facade.getQueueService().getQueueEntryById(queueEntry.getId()).getStatus());

            Invoice initialInvoice = facade.getBillingService()
                    .getInvoiceByConsultationId(consultation.getId())
                    .orElseThrow();
            assertEquals(InvoiceStatus.UNPAID, initialInvoice.getStatus());
            // 500 (consultation) + 250 (ECG) + 150 (CBC) = 900.0
            assertEquals(900.0, initialInvoice.getTotal(), 0.001);
            assertEquals(3, initialInvoice.getItems().size());
            facade.logout();

            // 4. Pharmacist dispenses prescription and bills invoice (auto-resolved via 2-arg overload)
            facade.login("ph1", "pass");
            Invoice updatedInvoice = facade.dispensePrescriptionAndBill(consultation.getPrescriptionId(), false);
            assertEquals(initialInvoice.getId(), updatedInvoice.getId());
            // + (4 * 25 = 100) + (2 * 15 = 30) = 1030.0
            assertEquals(1030.0, updatedInvoice.getTotal(), 0.001);
            assertEquals(5, updatedInvoice.getItems().size());
            assertEquals(8, facade.getPharmacyService().getMedicationById(panadol.getId()).getStockQuantity());
            assertEquals(18, facade.getPharmacyService().getMedicationById(aspirin.getId()).getStockQuantity());
            assertEquals(PrescriptionStatus.DISPENSED,
                    facade.getClinicalService().getPrescriptionById(consultation.getPrescriptionId()).getStatus());
            facade.logout();

            // 5. Accountant applies discount and records partial + final payments
            facade.login("acc1", "pass");
            Invoice discounted = facade.getBillingService().applyDiscount(
                    updatedInvoice.getId(), 10.0, DiscountDecorator.DiscountType.PERCENTAGE, "Insurance 10%");
            // 10% of 1030 = 103 -> net total = 927.0
            assertEquals(103.0, discounted.getDiscount(), 0.001);
            assertEquals(927.0, discounted.getTotal(), 0.001);

            Invoice partial = facade.getBillingService().processPayment(discounted.getId(), 500.0, "CASH");
            assertEquals(InvoiceStatus.PARTIALLY_PAID, partial.getStatus());
            assertEquals(427.0, partial.getRemainingBalance(), 0.001);

            assertThrows(InvalidOperationException.class,
                    () -> facade.getBillingService().processPayment(discounted.getId(), 500.0, "CARD"));

            Invoice paid = facade.getBillingService().processPayment(discounted.getId(), 427.0, "CARD");
            assertEquals(InvoiceStatus.PAID, paid.getStatus());
            assertEquals(0.0, paid.getRemainingBalance(), 0.001);
            facade.logout();

            // 6. Admin verifies reports and activity logs (Observer wired across all modules)
            facade.login("admin", "admin123");
            LocalDate today = LocalDate.now();
            assertEquals(927.0, facade.getReportService().getTotalRevenueBetween(today, today), 0.001);
            assertEquals(927.0, facade.getReportService().getDailyRevenueBetween(today, today).get(today), 0.001);
            assertEquals(1L, facade.getReportService().getAppointmentStatsForDate(visitDate).get("COMPLETED"));
            assertEquals(1L, facade.getReportService().getCompletedConsultationsCount(today));
            assertEquals(0.0, facade.getReportService().getTotalOutstandingBalance(), 0.001);
            assertEquals(1L, facade.getReportService().getInvoiceStatusCounts().get(InvoiceStatus.PAID));
            assertEquals(1L, facade.getReportService().getAppointmentCountsByDepartmentId().get(cardiology.getId()));

            Set<EventType> loggedTypes = facade.getActivityLogService().getAllActivities().stream()
                    .map(ActivityLog::getEventType)
                    .collect(Collectors.toSet());
            assertTrue(loggedTypes.containsAll(Set.of(
                    EventType.PATIENT_REGISTERED,
                    EventType.APPOINTMENT_BOOKED,
                    EventType.APPOINTMENT_UPDATED,
                    EventType.QUEUE_UPDATED,
                    EventType.PATIENT_CALLED,
                    EventType.CONSULTATION_COMPLETED,
                    EventType.PRESCRIPTION_DISPENSED,
                    EventType.LOW_STOCK_ALERT,
                    EventType.PAYMENT_RECEIVED
            )));

            // 7. Second fresh AppContext reloads all 11 JSON files from disk cleanly
            AppContext reloadedContext = AppContext.create(tempDir);
            HospitalFacade reloaded = reloadedContext.getFacade();

            Doctor reloadedDoctor = reloaded.getDoctorService().getDoctorById(drAhmed.getId());
            assertEquals(EnumSet.allOf(DayOfWeek.class), reloadedDoctor.getWorkingDays());
            assertEquals(LocalTime.of(9, 0), reloadedDoctor.getShiftStart());
            assertEquals(500.0, reloadedDoctor.getConsultationFee(), 0.001);

            Patient reloadedPatient = reloaded.getPatientService().getPatientById(patient.getId());
            assertEquals(LocalDate.of(1995, 5, 14), reloadedPatient.getDateOfBirth());

            Appointment reloadedApt = reloaded.getAppointmentService().getAppointmentById(appointment.getId());
            assertEquals(visitDate, reloadedApt.getDate());
            assertEquals(LocalTime.of(10, 0), reloadedApt.getTimeSlot());
            assertEquals(AppointmentStatus.COMPLETED, reloadedApt.getStatus());

            Consultation reloadedCon = reloaded.getClinicalService().getConsultationById(consultation.getId());
            assertEquals("125/80", reloadedCon.getVitalSigns().getBloodPressure());
            assertEquals(List.of("ECG", "CBC"), reloadedCon.getRequestedTests());

            Invoice reloadedInv = reloaded.getBillingService().getInvoiceById(paid.getId());
            assertEquals(InvoiceStatus.PAID, reloadedInv.getStatus());
            assertEquals(2, reloadedInv.getPayments().size());
            assertEquals(927.0, reloadedInv.getPaidAmount(), 0.001);
            assertFalse(reloaded.getActivityLogService().getAllActivities().isEmpty());
        }

        @Test
        void dispensePrescriptionAndBill_onAlreadyPaidInvoice_transitionsToPartiallyPaid(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("General", "General clinic");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.gen", "pass", "Dr. Gen", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Gen", dept.getId(), 300.0)
            );
            Medication med = facade.getPharmacyService().addOrRestockMedication(
                    new Medication(null, "Amoxicillin", "Antibiotic", 30, 5, 40.0));
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Mona", "01022223333"));
            Appointment apt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(9, 0), "Checkup");
            apt.setDate(LocalDate.now());

            facade.checkInAppointment(apt.getId(), PriorityLevel.NORMAL);
            facade.getQueueService().callNextPatient(doc.getId());
            facade.startConsultation(apt.getId());
            Consultation con = facade.completeConsultation(
                    apt.getId(),
                    new ConsultationBuilder(apt.getId(), patient.getId(), doc.getId()).withDiagnosis("Infection"),
                    List.of(new PrescriptionItem(med.getId(), med.getName(), "500mg", "3x", 5, 3, "With water"))
            );

            Invoice invoice = facade.getBillingService().getInvoiceByConsultationId(con.getId()).orElseThrow();
            Invoice paidConsultation = facade.getBillingService().processPayment(invoice.getId(), 300.0, "CASH");
            assertEquals(InvoiceStatus.PAID, paidConsultation.getStatus());

            // Now patient visits pharmacy after paying consultation fee
            Invoice afterPharmacy = facade.dispensePrescriptionAndBill(con.getPrescriptionId(), false);
            assertEquals(InvoiceStatus.PARTIALLY_PAID, afterPharmacy.getStatus());
            assertEquals(420.0, afterPharmacy.getTotal(), 0.001);
            assertEquals(300.0, afterPharmacy.getPaidAmount(), 0.001);
            assertEquals(120.0, afterPharmacy.getRemainingBalance(), 0.001);
        }
    }

    @Nested
    class CancelAndNoShowAndStrategyTests {

        @Test
        void cancelAppointment_checkedIn_cancelsAppointmentAndRemovesActiveQueueEntry(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Derm", "Skin");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.derm", "pass", "Dr. Derm", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Derm", dept.getId(), 250.0)
            );
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Youssef", "01033334444"));
            Appointment apt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(11, 0), null);
            apt.setDate(LocalDate.now());

            QueueEntry entry = facade.checkInAppointment(apt.getId(), PriorityLevel.HIGH);
            assertEquals(1L, facade.getReportService().getWaitingPatientsCount());

            facade.cancelAppointment(apt.getId());
            assertEquals(AppointmentStatus.CANCELLED,
                    facade.getAppointmentService().getAppointmentById(apt.getId()).getStatus());
            assertTrue(facade.getQueueService().getQueueEntryByAppointmentId(apt.getId()).isEmpty());
            assertEquals(0L, facade.getReportService().getWaitingPatientsCount());
            assertThrows(InvalidOperationException.class,
                    () -> facade.getQueueService().getQueueEntryById(entry.getId()));
        }

        @Test
        void markQueueNoShow_updatesBothQueueAndAppointment_andStrategySwitchingChangesOrder(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Ortho", "Bones");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.ortho", "pass", "Dr. Ortho", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Ortho", dept.getId(), 400.0)
            );
            Patient p1 = facade.getPatientService().registerPatient(buildPatient("Normal Patient", "01044440001"));
            Patient p2 = facade.getPatientService().registerPatient(buildPatient("Urgent Patient", "01044440002"));
            Appointment a1 = facade.getAppointmentService().bookAppointment(
                    p1.getId(), doc.getId(), tomorrow(), LocalTime.of(9, 0), null);
            Appointment a2 = facade.getAppointmentService().bookAppointment(
                    p2.getId(), doc.getId(), tomorrow(), LocalTime.of(9, 30), null);
            a1.setDate(LocalDate.now());
            a2.setDate(LocalDate.now());

            QueueEntry q1 = facade.checkInAppointment(a1.getId(), PriorityLevel.NORMAL);
            QueueEntry q2 = facade.checkInAppointment(a2.getId(), PriorityLevel.URGENT);

            // Default AppContext strategy is PriorityQueueStrategy -> URGENT called first
            QueueEntry firstCalled = facade.getQueueService().callNextPatient(doc.getId());
            assertEquals(q2.getId(), firstCalled.getId());

            facade.markQueueNoShow(q2.getId());
            assertEquals(QueueStatus.NO_SHOW, facade.getQueueService().getQueueEntryById(q2.getId()).getStatus());
            assertEquals(AppointmentStatus.NO_SHOW,
                    facade.getAppointmentService().getAppointmentById(a2.getId()).getStatus());

            // Switching to FIFO strategy selects remaining waiting patient cleanly
            facade.getQueueService().setOrderingStrategy(new FifoQueueStrategy());
            QueueEntry secondCalled = facade.getQueueService().callNextPatient(doc.getId());
            assertEquals(q1.getId(), secondCalled.getId());
        }
    }

    @Nested
    class ReferentialIntegrityAndRbacTests {

        @Test
        void deleteDepartment_blocksLinkedActiveInactiveDoctorAndAppointments(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department cardio = facade.getDepartmentService().addDepartment("Cardiology", "Heart");
            Department emptyDept = facade.getDepartmentService().addDepartment("Dentistry", "Teeth");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.cardio", "pass", "Dr. Cardio", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Cardio", cardio.getId(), 500.0)
            );

            // Blocked by active doctor
            assertThrows(InvalidOperationException.class, () -> facade.deleteDepartment(cardio.getId()));

            // Still blocked when doctor is deactivated
            facade.getDoctorService().deactivateDoctor(doc.getId());
            assertThrows(InvalidOperationException.class, () -> facade.deleteDepartment(cardio.getId()));

            // Re-activate, book appointment in cardio, then move doctor to emptyDept -> cardio still blocked by appointment
            facade.getDoctorService().activateDoctor(doc.getId());
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Kareem", "01055556666"));
            facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(10, 0), null);

            doc.setDepartmentId(emptyDept.getId());
            facade.getDoctorService().updateDoctor(doc);
            assertThrows(InvalidOperationException.class, () -> facade.deleteDepartment(cardio.getId()));

            // Unreferenced department deletes cleanly
            Department unused = facade.getDepartmentService().addDepartment("ENT", "Ear Nose Throat");
            facade.deleteDepartment(unused.getId());
            assertFalse(facade.getDepartmentService().departmentExists(unused.getId()));
        }

        @Test
        void deleteDoctor_unreferenced_deletesDoctorAndLinkedUserAndFreesDepartment(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Radiology", "Imaging");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.rad", "pass", "Dr. Rad", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Rad", dept.getId(), 350.0)
            );
            String linkedUserId = doc.getUserId();

            // Department deletion blocked while doctor exists
            assertThrows(InvalidOperationException.class, () -> facade.deleteDepartment(dept.getId()));

            // Non-admin blocked from deleting doctor
            facade.getAuthService().createUser(new User(null, "rec.del", "pass", "Rec", Role.RECEPTIONIST));
            facade.logout();
            facade.login("rec.del", "pass");
            assertThrows(UnauthorizedAccessException.class, () -> facade.deleteDoctor(doc.getId()));
            facade.logout();

            // Admin deletes unreferenced doctor -> both doctor and linked user removed, department now deletable
            facade.login("admin", "admin123");
            facade.deleteDoctor(doc.getId());
            assertThrows(InvalidOperationException.class, () -> facade.getDoctorService().getDoctorById(doc.getId()));
            assertTrue(facade.getAuthService().getAllUsers().stream()
                    .noneMatch(u -> linkedUserId.equals(u.getId())));

            facade.deleteDepartment(dept.getId());
            assertFalse(facade.getDepartmentService().departmentExists(dept.getId()));
        }

        @Test
        void deleteDoctor_blockedWhenReferencedByAppointmentOrConsultation(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Pediatrics", "Kids");
            Doctor docWithApt = facade.createDoctorWithAccount(
                    new User(null, "dr.ped1", "pass", "Dr. Ped One", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Ped One", dept.getId(), 300.0)
            );
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Laila", "01055551122"));
            facade.getAppointmentService().bookAppointment(
                    patient.getId(), docWithApt.getId(), tomorrow(), LocalTime.of(10, 0), null);

            InvalidOperationException aptEx = assertThrows(
                    InvalidOperationException.class,
                    () -> facade.deleteDoctor(docWithApt.getId())
            );
            assertTrue(aptEx.getMessage().toLowerCase().contains("deactivate"));
            assertNotNull(facade.getDoctorService().getDoctorById(docWithApt.getId()));

            // Doctor referenced only by a consultation (no appointment row) is also blocked
            Doctor docWithCon = facade.createDoctorWithAccount(
                    new User(null, "dr.ped2", "pass", "Dr. Ped Two", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Ped Two", dept.getId(), 300.0)
            );
            facade.getClinicalService().saveConsultation(
                    new ConsultationBuilder("APT-ORPHAN", patient.getId(), docWithCon.getId())
                            .withDiagnosis("Routine check")
            );

            InvalidOperationException conEx = assertThrows(
                    InvalidOperationException.class,
                    () -> facade.deleteDoctor(docWithCon.getId())
            );
            assertTrue(conEx.getMessage().toLowerCase().contains("deactivate"));
            assertNotNull(facade.getDoctorService().getDoctorById(docWithCon.getId()));
        }

        @Test
        void rbacAndDoctorOwnership_enforcedAcrossAllFacadeOperations(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();

            // Unauthenticated calls blocked
            assertThrows(UnauthorizedAccessException.class,
                    () -> facade.checkInAppointment("APT-1001", PriorityLevel.NORMAL));
            assertThrows(UnauthorizedAccessException.class,
                    () -> facade.deleteDepartment("DEPT-1001"));

            facade.login("admin", "admin123");
            facade.getAuthService().createUser(new User(null, "rec", "pass", "Rec", Role.RECEPTIONIST));
            facade.getAuthService().createUser(new User(null, "ph", "pass", "Ph", Role.PHARMACIST));
            facade.getAuthService().createUser(new User(null, "acc", "pass", "Acc", Role.ACCOUNTANT));

            Department dept = facade.getDepartmentService().addDepartment("Neurology", "Brain");
            Doctor doc1 = facade.createDoctorWithAccount(
                    new User(null, "dr1", "pass", "Dr. One", Role.DOCTOR),
                    buildDoctorTemplate("Dr. One", dept.getId(), 400.0)
            );
            Doctor doc2 = facade.createDoctorWithAccount(
                    new User(null, "dr2", "pass", "Dr. Two", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Two", dept.getId(), 450.0)
            );
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Salma", "01066667777"));
            Appointment apt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc1.getId(), tomorrow(), LocalTime.of(10, 0), null);
            apt.setDate(LocalDate.now());
            facade.checkInAppointment(apt.getId(), PriorityLevel.NORMAL);
            facade.getQueueService().callNextPatient(doc1.getId());
            facade.logout();

            // Pharmacist cannot check in or cancel
            facade.login("ph", "pass");
            assertThrows(UnauthorizedAccessException.class,
                    () -> facade.checkInAppointment(apt.getId(), PriorityLevel.NORMAL));
            assertThrows(UnauthorizedAccessException.class,
                    () -> facade.cancelAppointment(apt.getId()));
            facade.logout();

            // Receptionist cannot start or complete consultation or dispense
            facade.login("rec", "pass");
            assertThrows(UnauthorizedAccessException.class, () -> facade.startConsultation(apt.getId()));
            assertThrows(UnauthorizedAccessException.class,
                    () -> facade.dispensePrescriptionAndBill("RX-1001", false));
            facade.logout();

            // Accountant cannot delete department or create doctor with account
            facade.login("acc", "pass");
            assertThrows(UnauthorizedAccessException.class, () -> facade.deleteDepartment(dept.getId()));
            assertThrows(UnauthorizedAccessException.class, () -> facade.createDoctorWithAccount(
                    new User(null, "dr3", "pass", "Dr. Three", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Three", dept.getId(), 300.0)));
            facade.logout();

            // Doctor 2 cannot start Doctor 1's appointment (ownership guard)
            facade.login("dr2", "pass");
            assertThrows(UnauthorizedAccessException.class, () -> facade.startConsultation(apt.getId()));
            facade.logout();

            // Doctor 1 can start their own appointment, but Doctor 2 still cannot complete it
            facade.login("dr1", "pass");
            facade.startConsultation(apt.getId());
            facade.logout();

            facade.login("dr2", "pass");
            ConsultationBuilder builder = new ConsultationBuilder(apt.getId(), patient.getId(), doc1.getId())
                    .withDiagnosis("Headache");
            assertThrows(UnauthorizedAccessException.class,
                    () -> facade.completeConsultation(apt.getId(), builder, List.of()));
            facade.logout();
        }
    }

    @Nested
    class RollbackAndValidationTests {

        @Test
        void createDoctorWithAccount_invalidSchedule_rollsBackCreatedUser(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Pediatrics", "Kids");
            int userCountBefore = facade.getAuthService().getAllUsers().size();

            Doctor invalidDoctor = buildDoctorTemplate("Dr. Bad Shift", dept.getId(), -100.0);
            assertThrows(InvalidOperationException.class, () -> facade.createDoctorWithAccount(
                    new User(null, "dr.bad", "pass", "Dr. Bad Shift", Role.DOCTOR),
                    invalidDoctor
            ));

            assertEquals(userCountBefore, facade.getAuthService().getAllUsers().size());
            assertTrue(facade.getDoctorService().getAllDoctors().isEmpty());
        }

        @Test
        void completeConsultation_strictInProgressAndLabPricePreValidation(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Internal", "Internal med");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.int", "pass", "Dr. Int", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Int", dept.getId(), 350.0)
            );
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Tarek", "01077778888"));
            Appointment apt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(12, 0), null);
            apt.setDate(LocalDate.now());
            facade.checkInAppointment(apt.getId(), PriorityLevel.NORMAL);

            ConsultationBuilder builder = new ConsultationBuilder(apt.getId(), patient.getId(), doc.getId())
                    .withDiagnosis("Flu")
                    .withRequestedTests(List.of("CBC"));

            // Must be IN_PROGRESS (throws InvalidStateTransitionException while CHECKED_IN)
            assertThrows(InvalidStateTransitionException.class,
                    () -> facade.completeConsultation(apt.getId(), builder, List.of(), Map.of("CBC", 120.0)));
            assertTrue(facade.getClinicalService().getAllConsultations().isEmpty());

            // Start consultation (must call patient first), then fail lab price pre-validation (missing price & negative price)
            facade.getQueueService().callNextPatient(doc.getId());
            facade.startConsultation(apt.getId());
            assertThrows(InvalidOperationException.class,
                    () -> facade.completeConsultation(apt.getId(), builder, List.of(), Map.of()));
            assertThrows(InvalidOperationException.class,
                    () -> facade.completeConsultation(apt.getId(), builder, List.of(), Map.of("CBC", -10.0)));
            assertTrue(facade.getClinicalService().getAllConsultations().isEmpty());
            assertEquals(AppointmentStatus.IN_PROGRESS,
                    facade.getAppointmentService().getAppointmentById(apt.getId()).getStatus());
        }

        @Test
        void checkInAndCancel_queuePersistenceFailure_rollsBackAppointmentStatus(@TempDir Path tempDir) {
            FailingHarness harness = new FailingHarness(tempDir);
            HospitalFacade facade = harness.facade;
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Surgery", "Surgical");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.surg", "pass", "Dr. Surg", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Surg", dept.getId(), 600.0)
            );
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Hassan", "01088881111"));
            Appointment apt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(10, 0), null);
            apt.setDate(LocalDate.now());

            // 1. Fail queue save on check-in -> Appointment reverts to BOOKED
            harness.queueRepo.failNextSave = true;
            assertThrows(DataPersistenceException.class,
                    () -> facade.checkInAppointment(apt.getId(), PriorityLevel.HIGH));
            assertEquals(AppointmentStatus.BOOKED,
                    facade.getAppointmentService().getAppointmentById(apt.getId()).getStatus());

            // 2. Succeed check-in, then fail queue delete on cancel -> Appointment reverts to CHECKED_IN
            QueueEntry entry = facade.checkInAppointment(apt.getId(), PriorityLevel.HIGH);
            harness.queueRepo.failNextDelete = true;
            assertThrows(DataPersistenceException.class, () -> facade.cancelAppointment(apt.getId()));
            assertEquals(AppointmentStatus.CHECKED_IN,
                    facade.getAppointmentService().getAppointmentById(apt.getId()).getStatus());
            assertEquals(QueueStatus.WAITING,
                    facade.getQueueService().getQueueEntryById(entry.getId()).getStatus());
        }

        @Test
        void completeConsultation_invoiceSaveFailure_rollsBackConsultationPrescriptionAppointmentAndQueue(
                @TempDir Path tempDir) {
            FailingHarness harness = new FailingHarness(tempDir);
            HospitalFacade facade = harness.facade;
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Pulm", "Lungs");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.pulm", "pass", "Dr. Pulm", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Pulm", dept.getId(), 400.0)
            );
            Medication med = facade.getPharmacyService().addOrRestockMedication(
                    new Medication(null, "Ventolin", "Inhaler", 15, 5, 80.0));
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Nadia", "01088882222"));
            Appointment apt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(11, 0), null);
            apt.setDate(LocalDate.now());
            QueueEntry entry = facade.checkInAppointment(apt.getId(), PriorityLevel.NORMAL);
            facade.getQueueService().callNextPatient(doc.getId());
            facade.startConsultation(apt.getId());

            harness.invoiceRepo.failNextSave = true;
            ConsultationBuilder builder = new ConsultationBuilder(apt.getId(), patient.getId(), doc.getId())
                    .withDiagnosis("Asthma");
            List<PrescriptionItem> items = List.of(
                    new PrescriptionItem(med.getId(), med.getName(), "100mcg", "PRN", 30, 1, "As needed"));

            assertThrows(DataPersistenceException.class,
                    () -> facade.completeConsultation(apt.getId(), builder, items));

            assertTrue(facade.getClinicalService().getAllConsultations().isEmpty());
            assertTrue(facade.getClinicalService().getAllPrescriptions().isEmpty());
            assertTrue(facade.getBillingService().getAllInvoices().isEmpty());
            assertEquals(AppointmentStatus.IN_PROGRESS,
                    facade.getAppointmentService().getAppointmentById(apt.getId()).getStatus());
            assertEquals(QueueStatus.IN_CONSULTATION,
                    facade.getQueueService().getQueueEntryById(entry.getId()).getStatus());
        }

        @Test
        void dispensePrescriptionAndBill_invoiceSaveFailure_runsCommandUndoAndRestoresStock(@TempDir Path tempDir) {
            FailingHarness harness = new FailingHarness(tempDir);
            HospitalFacade facade = harness.facade;
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Cardio", "Heart");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.c", "pass", "Dr. C", Role.DOCTOR),
                    buildDoctorTemplate("Dr. C", dept.getId(), 500.0)
            );
            Medication med = facade.getPharmacyService().addOrRestockMedication(
                    new Medication(null, "Augmentin", "Antibiotic", 10, 3, 60.0));
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Ziad", "01088883333"));
            Appointment apt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(13, 0), null);
            apt.setDate(LocalDate.now());
            facade.checkInAppointment(apt.getId(), PriorityLevel.NORMAL);
            facade.getQueueService().callNextPatient(doc.getId());
            facade.startConsultation(apt.getId());

            Consultation con = facade.completeConsultation(
                    apt.getId(),
                    new ConsultationBuilder(apt.getId(), patient.getId(), doc.getId()).withDiagnosis("Bronchitis"),
                    List.of(new PrescriptionItem(med.getId(), med.getName(), "1g", "2x", 7, 4, "After food"))
            );
            Invoice invoice = facade.getBillingService().getInvoiceByConsultationId(con.getId()).orElseThrow();

            // Simulate invoice persistence failure after pharmacy dispenses
            harness.invoiceRepo.failNextSave = true;
            assertThrows(DataPersistenceException.class,
                    () -> facade.dispensePrescriptionAndBill(con.getPrescriptionId(), invoice.getId(), false));

            // Stock and prescription must be completely restored by DispenseMedicationCommand.undo()
            assertEquals(10, facade.getPharmacyService().getMedicationById(med.getId()).getStockQuantity());
            Prescription restoredRx = facade.getClinicalService().getPrescriptionById(con.getPrescriptionId());
            assertEquals(PrescriptionStatus.PENDING, restoredRx.getStatus());
            assertEquals(0, restoredRx.getItems().get(0).getQuantityDispensed());
            assertEquals(500.0, facade.getBillingService().getInvoiceById(invoice.getId()).getTotal(), 0.001);

            // Verify restored state also persisted to disk cleanly
            HospitalFacade reloaded = AppContext.create(tempDir).getFacade();
            assertEquals(10, reloaded.getPharmacyService().getMedicationById(med.getId()).getStockQuantity());
            assertEquals(PrescriptionStatus.PENDING,
                    reloaded.getClinicalService().getPrescriptionById(con.getPrescriptionId()).getStatus());
        }

        @Test
        void deleteDoctor_userDeleteFailure_rollsBackDoctor(@TempDir Path tempDir) {
            FailingHarness harness = new FailingHarness(tempDir);
            HospitalFacade facade = harness.facade;
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Oncology", "Cancer care");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.onc", "pass", "Dr. Onc", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Onc", dept.getId(), 700.0)
            );
            String linkedUserId = doc.getUserId();

            harness.userRepo.failNextDelete = true;
            assertThrows(DataPersistenceException.class, () -> facade.deleteDoctor(doc.getId()));

            // Doctor record must be restored cleanly
            Doctor restored = facade.getDoctorService().getDoctorById(doc.getId());
            assertEquals(doc.getId(), restored.getId());
            assertEquals(linkedUserId, restored.getUserId());
            assertTrue(restored.isActive());
            assertTrue(facade.getAuthService().getAllUsers().stream()
                    .anyMatch(u -> linkedUserId.equals(u.getId())));
        }

        @Test
        void checkInAndStartConsultation_nonTodayAppointment_rejected(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("Neuro", "Brain");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.neuro", "pass", "Dr. Neuro", Role.DOCTOR),
                    buildDoctorTemplate("Dr. Neuro", dept.getId(), 400.0)
            );
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Future Patient", "01099990001"));
            Appointment futureApt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(10, 0), "Future visit");

            InvalidOperationException checkInEx = assertThrows(
                    InvalidOperationException.class,
                    () -> facade.checkInAppointment(futureApt.getId(), PriorityLevel.NORMAL)
            );
            assertTrue(checkInEx.getMessage().toLowerCase().contains("reschedule"));

            InvalidOperationException startEx = assertThrows(
                    InvalidOperationException.class,
                    () -> facade.startConsultation(futureApt.getId())
            );
            assertTrue(startEx.getMessage().toLowerCase().contains("reschedule"));
        }

        @Test
        void startConsultation_waitingQueueEntry_rejectedWithoutStateChange(@TempDir Path tempDir) {
            HospitalFacade facade = AppContext.create(tempDir).getFacade();
            facade.login("admin", "admin123");

            Department dept = facade.getDepartmentService().addDepartment("ENT", "Ear Nose Throat");
            Doctor doc = facade.createDoctorWithAccount(
                    new User(null, "dr.ent", "pass", "Dr. ENT", Role.DOCTOR),
                    buildDoctorTemplate("Dr. ENT", dept.getId(), 300.0)
            );
            Patient patient = facade.getPatientService().registerPatient(buildPatient("Waiting Patient", "01099990002"));
            Appointment apt = facade.getAppointmentService().bookAppointment(
                    patient.getId(), doc.getId(), tomorrow(), LocalTime.of(11, 0), "Checkup");
            apt.setDate(LocalDate.now());

            QueueEntry entry = facade.checkInAppointment(apt.getId(), PriorityLevel.NORMAL);
            assertEquals(QueueStatus.WAITING, entry.getStatus());

            InvalidOperationException ex = assertThrows(
                    InvalidOperationException.class,
                    () -> facade.startConsultation(apt.getId())
            );
            assertTrue(ex.getMessage().toLowerCase().contains("called"));

            // Both Appointment and QueueEntry must remain untouched
            assertEquals(AppointmentStatus.CHECKED_IN,
                    facade.getAppointmentService().getAppointmentById(apt.getId()).getStatus());
            assertEquals(QueueStatus.WAITING,
                    facade.getQueueService().getQueueEntryById(entry.getId()).getStatus());

            // Calling next directly on QueueService also rejects WAITING -> IN_CONSULTATION
            assertThrows(InvalidOperationException.class,
                    () -> facade.getQueueService().startConsultation(entry.getId()));
            assertEquals(QueueStatus.WAITING,
                    facade.getQueueService().getQueueEntryById(entry.getId()).getStatus());
        }
    }

    private static final class FailingHarness {
        final FailingRepository<User> userRepo;
        final FailingRepository<QueueEntry> queueRepo;
        final FailingRepository<Invoice> invoiceRepo;
        final HospitalFacade facade;

        FailingHarness(Path dir) {
            this.userRepo = new FailingRepository<>(new FileRepository<>(dir.resolve("users.json").toString(), User.class));
            DataRepository<Department> deptRepo = new FileRepository<>(dir.resolve("departments.json").toString(), Department.class);
            DataRepository<Doctor> doctorRepo = new FileRepository<>(dir.resolve("doctors.json").toString(), Doctor.class);
            DataRepository<ActivityLog> logRepo = new FileRepository<>(dir.resolve("activity_logs.json").toString(), ActivityLog.class);
            DataRepository<Patient> patientRepo = new FileRepository<>(dir.resolve("patients.json").toString(), Patient.class);
            DataRepository<Appointment> aptRepo = new FileRepository<>(dir.resolve("appointments.json").toString(), Appointment.class);
            this.queueRepo = new FailingRepository<>(new FileRepository<>(dir.resolve("queue_entries.json").toString(), QueueEntry.class));
            DataRepository<Consultation> conRepo = new FileRepository<>(dir.resolve("consultations.json").toString(), Consultation.class);
            DataRepository<Prescription> rxRepo = new FileRepository<>(dir.resolve("prescriptions.json").toString(), Prescription.class);
            DataRepository<Medication> medRepo = new FileRepository<>(dir.resolve("medications.json").toString(), Medication.class);
            this.invoiceRepo = new FailingRepository<>(new FileRepository<>(dir.resolve("invoices.json").toString(), Invoice.class));

            EventPublisher publisher = new EventPublisher();
            AuthService authService = new AuthService(userRepo);
            DepartmentService deptService = new DepartmentService(deptRepo);
            DoctorService doctorService = new DoctorService(doctorRepo, deptService, userRepo);
            ActivityLogService logService = new ActivityLogService(logRepo);
            publisher.subscribe(logService);

            PatientService patientService = new PatientService(patientRepo, publisher);
            AppointmentService appointmentService = new AppointmentService(aptRepo, patientService, doctorService, publisher);
            QueueService queueService = new QueueService(queueRepo, publisher, new PriorityQueueStrategy());
            ClinicalService clinicalService = new ClinicalService(conRepo, rxRepo, publisher);
            PharmacyService pharmacyService = new PharmacyService(medRepo, rxRepo, publisher);
            BillingService billingService = new BillingService(invoiceRepo, publisher);
            ReportService reportService = new ReportService(
                    patientRepo, aptRepo, queueRepo, conRepo, invoiceRepo, pharmacyService, logService);

            this.facade = new HospitalFacade(
                    authService, doctorService, deptService, logService,
                    patientService, appointmentService, queueService,
                    clinicalService, pharmacyService, billingService, reportService);
        }
    }

    private static final class FailingRepository<T extends Identifiable> implements DataRepository<T> {
        private final DataRepository<T> delegate;
        boolean failNextSave = false;
        boolean failNextDelete = false;

        FailingRepository(DataRepository<T> delegate) {
            this.delegate = delegate;
        }

        @Override
        public void save(T entity) {
            if (failNextSave) {
                failNextSave = false;
                throw new DataPersistenceException("Simulated disk write failure.");
            }
            delegate.save(entity);
        }

        @Override
        public Optional<T> findById(String id) {
            return delegate.findById(id);
        }

        @Override
        public List<T> findAll() {
            return delegate.findAll();
        }

        @Override
        public boolean deleteById(String id) {
            if (failNextDelete) {
                failNextDelete = false;
                throw new DataPersistenceException("Simulated disk delete failure.");
            }
            return delegate.deleteById(id);
        }
    }
}

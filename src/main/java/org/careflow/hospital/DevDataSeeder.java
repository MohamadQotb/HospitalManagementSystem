package org.careflow.hospital;

import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.InvoiceStatus;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.model.Payment;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.model.PrescriptionStatus;
import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.model.QueueStatus;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.model.VitalSigns;
import org.careflow.hospital.repository.FileRepository;
import org.careflow.hospital.service.auth.AuthService;
import org.careflow.hospital.service.auth.DepartmentService;
import org.careflow.hospital.service.auth.DoctorService;
import org.careflow.hospital.service.clinical.ConsultationBuilder;
import org.careflow.hospital.service.finance.BillingService;
import org.careflow.hospital.service.finance.PharmacyService;
import org.careflow.hospital.service.finance.decorator.DiscountDecorator;
import org.careflow.hospital.service.reception.AppointmentService;
import org.careflow.hospital.service.reception.PatientService;
import org.careflow.hospital.service.reception.QueueService;
import org.careflow.hospital.ui.util.LabTestCatalog;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Standalone development utility that wipes {@code data/*.json}, seeds
 * consistent,
 * realistic hospital test data through {@link AppContext},
 * {@link HospitalFacade}, and
 * the domain services, and runs a strict cross-entity integrity check before
 * reloading.
 */
public final class DevDataSeeder {
        private static final Path DATA_DIR = Path.of("data");
        private static final Set<DayOfWeek> ALL_DAYS = EnumSet.allOf(DayOfWeek.class);

        private DevDataSeeder() {
        }

        public static void main(String[] args) throws IOException {
                Path dataDir = args.length > 0 ? Path.of(args[0]) : DATA_DIR;
                wipeJsonFiles(dataDir);

                AppContext ctx = AppContext.create(dataDir);
                HospitalFacade facade = ctx.getFacade();
                AuthService authService = facade.getAuthService();
                DepartmentService deptService = facade.getDepartmentService();
                DoctorService doctorService = facade.getDoctorService();
                PatientService patientService = facade.getPatientService();
                AppointmentService appointmentService = facade.getAppointmentService();
                QueueService queueService = facade.getQueueService();
                PharmacyService pharmacyService = facade.getPharmacyService();
                BillingService billingService = facade.getBillingService();

                facade.login("admin", "admin123");

                // 1. Staff Users (all 5 roles; doctors created via createDoctorWithAccount
                // below)
                authService.createUser(new User(null, "reception", "pass123", "Mona El-Masry", Role.RECEPTIONIST));
                authService.createUser(new User(null, "pharmacist", "pass123", "Youssef Abdelrahman", Role.PHARMACIST));
                authService.createUser(new User(null, "accountant", "pass123", "Hana Mostafa", Role.ACCOUNTANT));
                User inactiveReceptionist = authService.createUser(
                                new User(null, "reception_old", "pass123", "Rami Fawzy", Role.RECEPTIONIST));
                authService.deactivateUser(inactiveReceptionist.getId());

                // 2. Departments (4 staffed + 1 empty Neurology for safe deleteDepartment test)
                Department cardiology = deptService.addDepartment("Cardiology",
                                "Heart and vascular diagnostics and care");
                Department pediatrics = deptService.addDepartment("Pediatrics",
                                "Infant, child, and adolescent medicine");
                Department orthopedics = deptService.addDepartment("Orthopedics",
                                "Bone, joint, and musculoskeletal treatment");
                Department dermatology = deptService.addDepartment("Dermatology", "Skin, hair, and nail conditions");
                deptService.addDepartment("Neurology", "Brain and nervous system clinic (unassigned)");

                // 3. Doctors (3 active with visits, 1 active with 0 visits, 1 inactive)
                Doctor drKarim = facade.createDoctorWithAccount(
                                new User(null, "dr.karim", "pass123", "Dr. Karim Hassan", Role.DOCTOR),
                                new Doctor(null, null, "Dr. Karim Hassan", "01010000001", cardiology.getId(),
                                                "Interventional Cardiology", ALL_DAYS, LocalTime.of(8, 0),
                                                LocalTime.of(20, 0), 30, 120.0));
                Doctor drNadia = facade.createDoctorWithAccount(
                                new User(null, "dr.nadia", "pass123", "Dr. Nadia Mansour", Role.DOCTOR),
                                new Doctor(null, null, "Dr. Nadia Mansour", "01010000002", pediatrics.getId(),
                                                "General Pediatrics", ALL_DAYS, LocalTime.of(8, 0), LocalTime.of(20, 0),
                                                30, 100.0));
                Doctor drTarek = facade.createDoctorWithAccount(
                                new User(null, "dr.tarek", "pass123", "Dr. Tarek El-Sayed", Role.DOCTOR),
                                new Doctor(null, null, "Dr. Tarek El-Sayed", "01010000003", orthopedics.getId(),
                                                "Sports Orthopedics", ALL_DAYS, LocalTime.of(8, 0), LocalTime.of(20, 0),
                                                30, 150.0));
                facade.createDoctorWithAccount(
                                new User(null, "dr.salma", "pass123", "Dr. Salma Farouk", Role.DOCTOR),
                                new Doctor(null, null, "Dr. Salma Farouk", "01010000004", dermatology.getId(),
                                                "Clinical Dermatology", ALL_DAYS, LocalTime.of(9, 0),
                                                LocalTime.of(17, 0), 30, 110.0));
                Doctor drOmar = facade.createDoctorWithAccount(
                                new User(null, "dr.omar", "pass123", "Dr. Omar Nabil", Role.DOCTOR),
                                new Doctor(null, null, "Dr. Omar Nabil", "01010000005", cardiology.getId(),
                                                "Electrophysiology", ALL_DAYS, LocalTime.of(10, 0), LocalTime.of(18, 0),
                                                30, 130.0));
                doctorService.deactivateDoctor(drOmar.getId());

                // 4. Patients (10 total; 4 with allergies; 1 with null DOB)
                Patient p1 = patientService.registerPatient(new Patient(null, "Amira Soliman", "01220001001",
                                "14 Corniche Rd, Alexandria", LocalDate.of(1988, 4, 12), "01229991001", "Penicillin"));
                Patient p2 = patientService.registerPatient(new Patient(null, "Mahmoud Adel", "01220001002",
                                "22 Smouha St, Alexandria", LocalDate.of(1975, 11, 3), "01229991002", "None"));
                Patient p3 = patientService.registerPatient(new Patient(null, "Laila Ibrahim", "01220001003",
                                "8 Gleem Ave, Alexandria", LocalDate.of(2016, 6, 20), "01229991003", "Peanuts"));
                Patient p4 = patientService.registerPatient(new Patient(null, "Khaled Mansy", "01220001004",
                                "55 Sporting Sq, Alexandria", LocalDate.of(1992, 1, 28), "01229991004", "Sulfa drugs"));
                Patient p5 = patientService.registerPatient(new Patient(null, "Dina Rashad", "01220001005",
                                "19 Stanley St, Alexandria", null, "01229991005", "Aspirin & Ibuprofen"));
                Patient p6 = patientService.registerPatient(new Patient(null, "Sherif Fouad", "01220001006",
                                "71 Roushdy Blvd, Alexandria", LocalDate.of(1969, 9, 15), "01229991006", "None"));
                Patient p7 = patientService.registerPatient(new Patient(null, "Nourhan Samir", "01220001007",
                                "3 Kafr Abdo Ln, Alexandria", LocalDate.of(1998, 7, 7), "01229991007", "None"));
                Patient p8 = patientService.registerPatient(new Patient(null, "Hassan Zaki", "01220001008",
                                "40 Miami Rd, Alexandria", LocalDate.of(1983, 2, 19), "01229991008", "None"));
                Patient p9 = patientService.registerPatient(new Patient(null, "Yasmin Kamel", "01220001009",
                                "12 San Stefano, Alexandria", LocalDate.of(2019, 12, 5), "01229991009", "None"));
                Patient p10 = patientService.registerPatient(new Patient(null, "Adham Talaat", "01220001010",
                                "91 Sidi Gaber, Alexandria", LocalDate.of(1995, 5, 30), "01229991010", "None"));

                // 5. Medications (12 total: 6 In Stock, 4 Low Stock, 2 Out of Stock)
                Medication mAmox = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Amoxicillin 500mg", "Antibiotic", 120, 20, 18.00));
                Medication mPara = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Paracetamol 500mg", "Analgesic", 200, 30, 8.50));
                Medication mAtor = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Atorvastatin 20mg", "Cardiology", 90, 15, 32.00));
                Medication mMetf = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Metformin 850mg", "Endocrine", 85, 15, 22.00));
                Medication mOmep = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Omeprazole 20mg", "Gastro", 75, 15, 24.00));
                Medication mCetir = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Cetirizine 10mg", "Antihistamine", 110, 20, 12.00));

                // 4 Low Stock items (<= reorderLevel)
                Medication mIbu = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Ibuprofen 400mg", "Anti-inflammatory", 4, 10, 14.00));
                pharmacyService.addOrRestockMedication(
                                new Medication(null, "Azithromycin 250mg", "Antibiotic", 6, 10, 40.00));
                pharmacyService.addOrRestockMedication(
                                new Medication(null, "Salbutamol Inhaler", "Respiratory", 5, 8, 55.00));
                Medication mAspir = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Aspirin 81mg", "Cardiology", 8, 12, 10.00));

                // 2 Out of Stock items (created via service with qty 1, then set to 0 via
                // FileRepository)
                Medication mInsul = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Insulin Glargine Pen", "Endocrine", 1, 5, 140.00));
                Medication mAmlod = pharmacyService.addOrRestockMedication(
                                new Medication(null, "Amlodipine 5mg", "Cardiology", 1, 10, 19.00));

                // 6. Bookings + Workflows (future host dates let
                // AppointmentService.bookAppointment succeed at any hour)
                LocalDateTime now = LocalDateTime.now().withNano(0);
                LocalDate today = now.toLocalDate();
                LocalDate stagePast = today.plusDays(10);
                LocalDate stageToday = today.plusDays(9);

                // Ensure every past visit date is strictly < today (within current month when
                // dayOfMonth >= 10)
                int maxCurrentMonthDaysBack = today.getDayOfMonth() - 1;
                int[] offsets = { 9, 8, 7, 5, 4, 3, 2, 1 };
                LocalDate[] pastDates = new LocalDate[offsets.length];
                for (int i = 0; i < offsets.length; i++) {
                        int d = maxCurrentMonthDaysBack >= offsets[i] ? offsets[i] : Math.max(1, offsets[i]);
                        pastDates[i] = today.minusDays(d);
                }

                record PastSeed(Patient patient, Doctor doctor, LocalTime slot, LocalDate targetDate,
                                String symptoms, String diagnosis, List<String> tests,
                                List<PrescriptionItem> rxItems, String rxAction,
                                String payMode, DiscountDecorator.DiscountType discType, double discVal,
                                String discReason) {
                }

                List<PastSeed> pastSeeds = List.of(
                                new PastSeed(p1, drKarim, LocalTime.of(9, 0), pastDates[0],
                                                "Mild chest tightness on exertion", "Essential Hypertension",
                                                List.of("Electrocardiogram (ECG)", "Lipid Panel"),
                                                List.of(new PrescriptionItem(mAtor.getId(), mAtor.getName(), "20mg",
                                                                "Once daily", 30, 30, "Take at night")),
                                                "DISPENSE", "FULL", null, 0, null),
                                new PastSeed(p2, drKarim, LocalTime.of(9, 30), pastDates[1],
                                                "Palpitations and fatigue", "Sinus Tachycardia",
                                                List.of("Electrocardiogram (ECG)"),
                                                List.of(new PrescriptionItem(mAspir.getId(), mAspir.getName(), "81mg",
                                                                "Once daily", 10, 2, "Low-dose daily")),
                                                "DISPENSE", "PARTIAL", DiscountDecorator.DiscountType.PERCENTAGE, 10.0,
                                                "Insurance adjustment"),
                                new PastSeed(p3, drNadia, LocalTime.of(10, 0), pastDates[2],
                                                "Fever and sore throat", "Acute Tonsillitis",
                                                List.of("Complete Blood Count (CBC)"),
                                                List.of(new PrescriptionItem(mAmox.getId(), mAmox.getName(), "250mg",
                                                                "Twice daily", 7, 14, "After meals"),
                                                                new PrescriptionItem(mPara.getId(), mPara.getName(),
                                                                                "250mg", "As needed", 5, 10,
                                                                                "For fever")),
                                                "DISPENSE", "FULL", null, 0, null),
                                new PastSeed(p4, drTarek, LocalTime.of(10, 30), pastDates[3],
                                                "Right knee swelling after running", "Patellar Tendinitis",
                                                List.of("Chest X-Ray"),
                                                List.of(new PrescriptionItem(mIbu.getId(), mIbu.getName(), "400mg",
                                                                "Twice daily", 5, 10, "With food")),
                                                "PENDING_SHORTAGE", "UNPAID", null, 0, null),
                                new PastSeed(p6, drKarim, LocalTime.of(11, 0), pastDates[4],
                                                "Routine cardiac follow-up", "Hyperlipidemia",
                                                List.of("Lipid Panel", "Blood Glucose (Fasting)"),
                                                List.of(new PrescriptionItem(mMetf.getId(), mMetf.getName(), "850mg",
                                                                "Once daily", 30, 15, "With dinner")),
                                                "DISPENSE", "FULL", DiscountDecorator.DiscountType.FIXED_AMOUNT, 25.0,
                                                "Senior citizen discount"),
                                new PastSeed(p7, drNadia, LocalTime.of(11, 30), pastDates[5],
                                                "Seasonal sneezing and itchy eyes", "Allergic Rhinitis",
                                                List.of(),
                                                List.of(new PrescriptionItem(mCetir.getId(), mCetir.getName(), "10mg",
                                                                "Once daily", 14, 14, "At bedtime")),
                                                "REJECT", "FULL", null, 0, null),
                                new PastSeed(p8, drTarek, LocalTime.of(12, 0), pastDates[6],
                                                "Lower back stiffness", "Lumbar Muscle Strain",
                                                List.of("Urinalysis"),
                                                List.of(new PrescriptionItem(mOmep.getId(), mOmep.getName(), "20mg",
                                                                "Once daily", 14, 14, "Before breakfast")),
                                                "DISPENSE", "PARTIAL", null, 0, null),
                                new PastSeed(p9, drNadia, LocalTime.of(12, 30), pastDates[7],
                                                "Persistent dry cough", "Mild Acute Bronchitis",
                                                List.of("Complete Blood Count (CBC)"),
                                                List.of(new PrescriptionItem(mPara.getId(), mPara.getName(), "250mg",
                                                                "Three times daily", 5, 10, "After food")),
                                                "PENDING_OK", "UNPAID", null, 0, null));

                Map<String, LocalDateTime> apptTimestamps = new LinkedHashMap<>();
                Map<String, LocalDateTime> conTimestamps = new LinkedHashMap<>();
                Map<String, LocalDateTime> rxTimestamps = new LinkedHashMap<>();
                Map<String, LocalDateTime> invTimestamps = new LinkedHashMap<>();
                Map<String, LocalDateTime> queueTimestamps = new LinkedHashMap<>();

                for (PastSeed s : pastSeeds) {
                        Appointment apt = appointmentService.bookAppointment(
                                        s.patient.getId(), s.doctor.getId(), stagePast, s.slot,
                                        "Seeded visit: " + s.diagnosis);
                        apt.setDate(today);
                        QueueEntry que = facade.checkInAppointment(apt.getId(), PriorityLevel.NORMAL);
                        queueService.callNextPatient(s.doctor.getId());
                        facade.startConsultation(apt.getId());

                        ConsultationBuilder builder = new ConsultationBuilder(apt.getId(), s.patient.getId(),
                                        s.doctor.getId())
                                        .withSymptoms(s.symptoms)
                                        .withVitalSigns(new VitalSigns("120/80", 78, 37.0, 98))
                                        .withDiagnosis(s.diagnosis)
                                        .withNotes("Follow up in 2 weeks if symptoms persist.")
                                        .withRequestedTests(s.tests);

                        Consultation con = facade.completeConsultation(apt.getId(), builder, s.rxItems,
                                        labPricesFor(s.tests));
                        Invoice inv = billingService.getInvoiceByConsultationId(con.getId()).orElseThrow();

                        if ("DISPENSE".equals(s.rxAction) && con.getPrescriptionId() != null) {
                                inv = facade.dispensePrescriptionAndBill(con.getPrescriptionId(), false);
                        } else if ("REJECT".equals(s.rxAction) && con.getPrescriptionId() != null) {
                                pharmacyService.rejectPrescription(con.getPrescriptionId());
                        }

                        if (s.discType != null && s.discVal > 0) {
                                inv = billingService.applyDiscount(inv.getId(), s.discVal, s.discType, s.discReason);
                        }

                        if ("FULL".equals(s.payMode)) {
                                billingService.processPayment(inv.getId(), inv.getRemainingBalance(), "Card");
                        } else if ("PARTIAL".equals(s.payMode)) {
                                double half = Math.round((inv.getRemainingBalance() * 0.5) * 100.0) / 100.0;
                                billingService.processPayment(inv.getId(), half, "Cash");
                        }

                        // Strictly non-decreasing timestamps anchored to past visit date/slot
                        LocalDateTime slotDt = s.targetDate.atTime(s.slot);
                        apptTimestamps.put(apt.getId(), slotDt);
                        queueTimestamps.put(que.getId(), slotDt.minusMinutes(10));
                        conTimestamps.put(con.getId(), slotDt.plusMinutes(20));
                        if (con.getPrescriptionId() != null) {
                                rxTimestamps.put(con.getPrescriptionId(), slotDt.plusMinutes(22));
                        }
                        invTimestamps.put(inv.getId(), slotDt.plusMinutes(25));
                }

                // --- Today's Mixed Status Appointments (strictly ordered workflow, zero hacks)
                // ---
                // Safe timeline anchor inside [today 00:00, now] for already-occurred events
                // today
                LocalDateTime dayStart = today.atStartOfDay();

                // 1. NO_SHOW (today, drKarim) — run BEFORE checking in drKarim's URGENT waiting
                // patient
                Appointment todayNoShow = appointmentService.bookAppointment(
                                p8.getId(), drKarim.getId(), stageToday, LocalTime.of(9, 0),
                                "No response at waiting room");
                todayNoShow.setDate(today);
                QueueEntry queNoShow = facade.checkInAppointment(todayNoShow.getId(), PriorityLevel.NORMAL);
                queueService.callNextPatient(drKarim.getId());
                facade.markQueueNoShow(queNoShow.getId());
                apptTimestamps.put(todayNoShow.getId(), today.atTime(9, 0));
                queueTimestamps.put(queNoShow.getId(), clampToday(today.atTime(8, 50), dayStart, now));

                // 2. COMPLETED (today, drNadia) — run BEFORE checking in drNadia's CALLED
                // patient
                Appointment todayCompleted = appointmentService.bookAppointment(
                                p3.getId(), drNadia.getId(), stageToday, LocalTime.of(10, 0), "Pediatric follow-up");
                todayCompleted.setDate(today);
                QueueEntry queDoneToday = facade.checkInAppointment(todayCompleted.getId(), PriorityLevel.NORMAL);
                queueService.callNextPatient(drNadia.getId());
                facade.startConsultation(todayCompleted.getId());
                List<String> todayTests = List.of("Blood Glucose (Fasting)");
                Consultation todayCon = facade.completeConsultation(
                                todayCompleted.getId(),
                                new ConsultationBuilder(todayCompleted.getId(), p3.getId(), drNadia.getId())
                                                .withSymptoms("Mild fatigue")
                                                .withVitalSigns(new VitalSigns("110/70", 88, 36.8, 99))
                                                .withDiagnosis("Routine Follow-Up — Normal")
                                                .withNotes("Patient recovering well.")
                                                .withRequestedTests(todayTests),
                                List.of(new PrescriptionItem(mCetir.getId(), mCetir.getName(), "5mg", "Once daily", 7,
                                                7, "Evening")),
                                labPricesFor(todayTests));
                Invoice todayInv = billingService.getInvoiceByConsultationId(todayCon.getId()).orElseThrow();
                todayInv = facade.dispensePrescriptionAndBill(todayCon.getPrescriptionId(), false);
                billingService.processPayment(todayInv.getId(), todayInv.getRemainingBalance(), "Card");

                // Ensure today's completed visit chain is <= now and strictly non-decreasing
                // without spilling into yesterday
                LocalDateTime todayBase = clampToday(today.atTime(10, 0), dayStart, now.minusMinutes(10));
                apptTimestamps.put(todayCompleted.getId(), today.atTime(10, 0));
                queueTimestamps.put(queDoneToday.getId(), maxOf(dayStart, todayBase.minusMinutes(5)));
                conTimestamps.put(todayCon.getId(), todayBase);
                rxTimestamps.put(todayCon.getPrescriptionId(), todayBase.plusMinutes(2));
                invTimestamps.put(todayInv.getId(), todayBase.plusMinutes(4));

                // 3. IN_PROGRESS + IN_CONSULTATION (today, drTarek) — run BEFORE checking in
                // drTarek's HIGH waiting patient
                Appointment todayInProgress = appointmentService.bookAppointment(
                                p2.getId(), drTarek.getId(), stageToday, LocalTime.of(13, 0),
                                "Shoulder pain evaluation");
                todayInProgress.setDate(today);
                QueueEntry queInConsult = facade.checkInAppointment(todayInProgress.getId(), PriorityLevel.NORMAL);
                queueService.callNextPatient(drTarek.getId());
                facade.startConsultation(todayInProgress.getId());
                apptTimestamps.put(todayInProgress.getId(), today.atTime(13, 0));
                queueTimestamps.put(queInConsult.getId(), clampToday(today.atTime(12, 45), dayStart, now));

                // 4. CHECKED_IN + CALLED (today, drNadia)
                Appointment todayCalled = appointmentService.bookAppointment(
                                p5.getId(), drNadia.getId(), stageToday, LocalTime.of(13, 30),
                                "General wellness check");
                todayCalled.setDate(today);
                facade.checkInAppointment(todayCalled.getId(), PriorityLevel.NORMAL);
                QueueEntry queCalled = queueService.callNextPatient(drNadia.getId());
                apptTimestamps.put(todayCalled.getId(), today.atTime(13, 30));
                queueTimestamps.put(queCalled.getId(), clampToday(today.atTime(13, 15), dayStart, now));

                // 5. CHECKED_IN + WAITING URGENT (today, drKarim)
                Appointment todayCheckedInUrgent = appointmentService.bookAppointment(
                                p1.getId(), drKarim.getId(), stageToday, LocalTime.of(14, 0),
                                "Acute chest discomfort follow-up");
                todayCheckedInUrgent.setDate(today);
                QueueEntry queWaitingUrgent = facade.checkInAppointment(todayCheckedInUrgent.getId(),
                                PriorityLevel.URGENT);
                apptTimestamps.put(todayCheckedInUrgent.getId(), today.atTime(14, 0));
                queueTimestamps.put(queWaitingUrgent.getId(), clampToday(today.atTime(13, 45), dayStart, now));

                // 6. CHECKED_IN + WAITING HIGH (today, drTarek)
                Appointment todayCheckedInHigh = appointmentService.bookAppointment(
                                p4.getId(), drTarek.getId(), stageToday, LocalTime.of(14, 30),
                                "Post-injury splint check");
                todayCheckedInHigh.setDate(today);
                QueueEntry queWaitingHigh = facade.checkInAppointment(todayCheckedInHigh.getId(), PriorityLevel.HIGH);
                apptTimestamps.put(todayCheckedInHigh.getId(), today.atTime(14, 30));
                queueTimestamps.put(queWaitingHigh.getId(), clampToday(today.atTime(14, 10), dayStart, now));

                // 7. BOOKED (today, drKarim)
                Appointment todayBooked = appointmentService.bookAppointment(
                                p10.getId(), drKarim.getId(), stageToday, LocalTime.of(15, 0),
                                "Annual cardiac checkup");
                apptTimestamps.put(todayBooked.getId(), today.atTime(15, 0));

                // 8. CANCELLED (today, drKarim)
                Appointment todayCancelled = appointmentService.bookAppointment(
                                p7.getId(), drKarim.getId(), stageToday, LocalTime.of(16, 0),
                                "Patient requested cancellation");
                facade.cancelAppointment(todayCancelled.getId());
                apptTimestamps.put(todayCancelled.getId(), today.atTime(16, 0));

                // --- Future BOOKED Appointments (next 3 days, strictly BOOKED with no
                // queue/clinical/billing records) ---
                appointmentService.bookAppointment(p1.getId(), drKarim.getId(), today.plusDays(1), LocalTime.of(10, 0),
                                "Blood pressure review");
                appointmentService.bookAppointment(p6.getId(), drTarek.getId(), today.plusDays(1), LocalTime.of(11, 0),
                                "Knee MRI review");
                appointmentService.bookAppointment(p9.getId(), drNadia.getId(), today.plusDays(2), LocalTime.of(9, 30),
                                "Vaccination schedule");
                appointmentService.bookAppointment(p10.getId(), drKarim.getId(), today.plusDays(3), LocalTime.of(14, 0),
                                "Lipid panel follow-up");

                // 7. Apply consistent backdates & 2 out-of-stock medications via FileRepository
                // directly
                applyBackdates(dataDir, apptTimestamps, conTimestamps, rxTimestamps, invTimestamps, queueTimestamps,
                                now, List.of(mInsul.getId(), mAmlod.getId()));

                facade.logout();

                // 8. Reload fresh AppContext & run strict integrity checks
                AppContext reloaded = AppContext.create(dataDir);
                verifyIntegrity(reloaded, today, now);
                printSummary(reloaded, today);
        }

        private static LocalDateTime clampToday(LocalDateTime preferred, LocalDateTime dayStart,
                        LocalDateTime upperBound) {
                LocalDateTime effectiveUpper = upperBound.isBefore(dayStart) ? dayStart : upperBound;
                if (preferred.isBefore(dayStart)) {
                        return dayStart;
                }
                return preferred.isAfter(effectiveUpper) ? effectiveUpper : preferred;
        }

        private static LocalDateTime maxOf(LocalDateTime a, LocalDateTime b) {
                return a.isAfter(b) ? a : b;
        }

        private static Map<String, Double> labPricesFor(List<String> tests) {
                Map<String, Double> prices = new LinkedHashMap<>();
                for (String test : tests) {
                        prices.put(test, LabTestCatalog.getDefaultPriceOrZero(test));
                }
                return prices;
        }

        private static void applyBackdates(Path dataDir,
                        Map<String, LocalDateTime> apptTimestamps,
                        Map<String, LocalDateTime> conTimestamps,
                        Map<String, LocalDateTime> rxTimestamps,
                        Map<String, LocalDateTime> invTimestamps,
                        Map<String, LocalDateTime> queueTimestamps,
                        LocalDateTime now,
                        List<String> outOfStockMedIds) {
                FileRepository<Appointment> apptRepo = new FileRepository<>(
                                dataDir.resolve("appointments.json").toString(), Appointment.class);
                for (Map.Entry<String, LocalDateTime> e : apptTimestamps.entrySet()) {
                        apptRepo.findById(e.getKey()).ifPresent(a -> {
                                a.setDate(e.getValue().toLocalDate());
                                a.setTimeSlot(e.getValue().toLocalTime());
                                apptRepo.save(a);
                        });
                }

                FileRepository<QueueEntry> qRepo = new FileRepository<>(
                                dataDir.resolve("queue_entries.json").toString(), QueueEntry.class);
                for (Map.Entry<String, LocalDateTime> e : queueTimestamps.entrySet()) {
                        qRepo.findById(e.getKey()).ifPresent(q -> {
                                q.setCheckInTime(e.getValue());
                                qRepo.save(q);
                        });
                }

                FileRepository<Consultation> conRepo = new FileRepository<>(
                                dataDir.resolve("consultations.json").toString(), Consultation.class);
                for (Map.Entry<String, LocalDateTime> e : conTimestamps.entrySet()) {
                        conRepo.findById(e.getKey()).ifPresent(c -> {
                                c.setConsultationDate(e.getValue());
                                conRepo.save(c);
                        });
                }

                FileRepository<Prescription> rxRepo = new FileRepository<>(
                                dataDir.resolve("prescriptions.json").toString(), Prescription.class);
                for (Map.Entry<String, LocalDateTime> e : rxTimestamps.entrySet()) {
                        rxRepo.findById(e.getKey()).ifPresent(rx -> {
                                rx.setIssuedAt(e.getValue());
                                rxRepo.save(rx);
                        });
                }

                FileRepository<Invoice> invRepo = new FileRepository<>(dataDir.resolve("invoices.json").toString(),
                                Invoice.class);
                for (Map.Entry<String, LocalDateTime> e : invTimestamps.entrySet()) {
                        invRepo.findById(e.getKey()).ifPresent(inv -> {
                                LocalDateTime invCreated = e.getValue();
                                inv.setCreatedAt(invCreated);
                                if (inv.getPayments() != null) {
                                        int i = 0;
                                        for (Payment p : inv.getPayments()) {
                                                LocalDateTime paidAt = invCreated.plusMinutes(2 + i * 2L);
                                                if (paidAt.isAfter(now)) {
                                                        paidAt = now;
                                                }
                                                if (paidAt.isBefore(invCreated)) {
                                                        paidAt = invCreated;
                                                }
                                                p.setPaidAt(paidAt);
                                                i++;
                                        }
                                }
                                invRepo.save(inv);
                        });
                }

                FileRepository<Medication> medRepo = new FileRepository<>(
                                dataDir.resolve("medications.json").toString(), Medication.class);
                for (String medId : outOfStockMedIds) {
                        medRepo.findById(medId).ifPresent(m -> {
                                m.setStockQuantity(0);
                                medRepo.save(m);
                        });
                }
        }

        private static void verifyIntegrity(AppContext ctx, LocalDate today, LocalDateTime now) {
                HospitalFacade f = ctx.getFacade();
                Map<String, Doctor> docsById = new HashMap<>();
                for (Doctor d : f.getDoctorService().getAllDoctors()) {
                        docsById.put(d.getId(), d);
                }

                List<Appointment> appts = f.getAppointmentService().getAllAppointments();
                Map<String, Appointment> apptsById = new HashMap<>();
                Set<String> doctorSlots = new HashSet<>();
                Set<String> patientSlots = new HashSet<>();

                for (Appointment a : appts) {
                        apptsById.put(a.getId(), a);
                        require(a.getDate() != null && a.getTimeSlot() != null,
                                        "Appointment missing date/slot: " + a.getId());

                        // Status vs Date consistency
                        if (a.getDate().isBefore(today)) {
                                require(a.getStatus() == AppointmentStatus.COMPLETED
                                                || a.getStatus() == AppointmentStatus.CANCELLED
                                                || a.getStatus() == AppointmentStatus.NO_SHOW,
                                                "Past appointment has non-terminal status: " + a.getId() + " ("
                                                                + a.getStatus() + ")");
                        } else if (a.getDate().isAfter(today)) {
                                require(a.getStatus() == AppointmentStatus.BOOKED,
                                                "Future appointment is not BOOKED: " + a.getId() + " (" + a.getStatus()
                                                                + ")");
                        }

                        // Doctor working days & clinic hours
                        Doctor d = docsById.get(a.getDoctorId());
                        require(d != null, "Appointment references missing doctor: " + a.getId());
                        require(d.getWorkingDays().contains(a.getDate().getDayOfWeek()),
                                        "Appointment on non-working day for doctor " + d.getId() + ": " + a.getId());
                        require(!a.getTimeSlot().isBefore(d.getShiftStart())
                                        && a.getTimeSlot().isBefore(d.getShiftEnd()),
                                        "Appointment outside doctor shift hours: " + a.getId());

                        // Zero double-booking per doctor or patient
                        String docKey = a.getDoctorId() + "|" + a.getDate() + "|" + a.getTimeSlot();
                        String patKey = a.getPatientId() + "|" + a.getDate() + "|" + a.getTimeSlot();
                        require(doctorSlots.add(docKey), "Doctor double-booked: " + docKey);
                        require(patientSlots.add(patKey), "Patient double-booked: " + patKey);
                }

                // Queue entry integrity
                Set<String> activeQueuedAppointments = new HashSet<>();
                for (QueueEntry q : f.getQueueService().getAllQueueEntries()) {
                        Appointment a = apptsById.get(q.getAppointmentId());
                        require(a != null, "Queue entry references missing appointment: " + q.getId());
                        require(!a.getDate().isAfter(today), "Queue entry linked to future appointment: " + q.getId());
                        require(q.getCheckInTime() != null && !q.getCheckInTime().isAfter(now),
                                        "Queue entry checkInTime is missing or in the future: " + q.getId());
                        require(q.getCheckInTime().toLocalDate().equals(a.getDate()),
                                        "Queue entry date does not match appointment date: " + q.getId());

                        if (q.getStatus() == QueueStatus.WAITING
                                        || q.getStatus() == QueueStatus.CALLED
                                        || q.getStatus() == QueueStatus.IN_CONSULTATION) {
                                require(a.getDate().equals(today), "Active queue entry is not on today: " + q.getId());
                                require(activeQueuedAppointments.add(a.getId()),
                                                "Duplicate active queue entry for: " + a.getId());
                        }
                }

                // Consultation -> Prescription -> Invoice -> Payment timestamp ordering
                Map<String, Consultation> consById = new HashMap<>();
                for (Consultation c : f.getClinicalService().getAllConsultations()) {
                        consById.put(c.getId(), c);
                        Appointment a = apptsById.get(c.getAppointmentId());
                        require(a != null && !a.getDate().isAfter(today),
                                        "Consultation linked to invalid/future appointment: " + c.getId());
                        require(c.getConsultationDate() != null && !c.getConsultationDate().isAfter(now),
                                        "Consultation timestamp is missing or in the future: " + c.getId());
                        if (a.getDate().isBefore(today)) {
                                require(!c.getConsultationDate().isBefore(a.getDate().atTime(a.getTimeSlot())),
                                                "Consultation predates past appointment: " + c.getId());
                        }
                }

                for (Prescription rx : f.getClinicalService().getAllPrescriptions()) {
                        Consultation c = consById.get(rx.getConsultationId());
                        require(c != null, "Prescription references missing consultation: " + rx.getId());
                        require(rx.getIssuedAt() != null && !rx.getIssuedAt().isAfter(now),
                                        "Prescription issuedAt is missing or in the future: " + rx.getId());
                        require(!rx.getIssuedAt().isBefore(c.getConsultationDate()),
                                        "Prescription predates consultation: " + rx.getId());
                }

                for (Invoice inv : f.getBillingService().getAllInvoices()) {
                        Consultation c = consById.get(inv.getConsultationId());
                        require(c != null, "Invoice references missing consultation: " + inv.getId());
                        require(inv.getCreatedAt() != null && !inv.getCreatedAt().isAfter(now),
                                        "Invoice createdAt is missing or in the future: " + inv.getId());
                        require(!inv.getCreatedAt().isBefore(c.getConsultationDate()),
                                        "Invoice predates consultation: " + inv.getId());
                        if (inv.getPayments() != null) {
                                for (Payment p : inv.getPayments()) {
                                        require(p.getPaidAt() != null && !p.getPaidAt().isAfter(now),
                                                        "Payment paidAt is missing or in the future: " + p.getId());
                                        require(!p.getPaidAt().isBefore(inv.getCreatedAt()),
                                                        "Payment predates invoice: " + p.getId());
                                }
                        }
                }
        }

        private static void require(boolean condition, String message) {
                if (!condition) {
                        throw new IllegalStateException("Integrity check failed: " + message);
                }
        }

        private static void wipeJsonFiles(Path dataDir) throws IOException {
                Files.createDirectories(dataDir);
                try (DirectoryStream<Path> stream = Files.newDirectoryStream(dataDir, "*.json")) {
                        for (Path file : stream) {
                                Files.deleteIfExists(file);
                        }
                }
        }

        private static void printSummary(AppContext verify, LocalDate today) {
                HospitalFacade f = verify.getFacade();
                List<User> users = f.getAuthService().getAllUsers();
                List<Department> depts = f.getDepartmentService().getAllDepartments();
                List<Doctor> docs = f.getDoctorService().getAllDoctors();
                List<Patient> patients = f.getPatientService().getAllPatients();
                List<Medication> meds = f.getPharmacyService().getAllMedications();
                List<Appointment> appts = f.getAppointmentService().getAllAppointments();
                List<QueueEntry> queue = f.getQueueService().getAllQueueEntries();
                List<Consultation> cons = f.getClinicalService().getAllConsultations();
                List<Prescription> rxs = f.getClinicalService().getAllPrescriptions();
                List<Invoice> invs = f.getBillingService().getAllInvoices();
                List<ActivityLog> logs = f.getActivityLogService().getRecentActivities(1000);

                System.out.println("=== CareFlow DevDataSeeder Verification ===");
                System.out.println("users.json         : " + users.size() + " (inactive="
                                + users.stream().filter(u -> !u.isActive()).count() + ")");
                System.out.println("departments.json   : " + depts.size());
                System.out.println("doctors.json       : " + docs.size() + " (inactive="
                                + docs.stream().filter(d -> !d.isActive()).count() + ")");
                System.out.println("patients.json      : " + patients.size()
                                + " (allergies="
                                + patients.stream()
                                                .filter(p -> p.getAllergies() != null
                                                                && !p.getAllergies().equalsIgnoreCase("None")
                                                                && !p.getAllergies().isBlank())
                                                .count()
                                + ", nullDOB=" + patients.stream().filter(p -> p.getDateOfBirth() == null).count()
                                + ")");
                System.out.println("medications.json   : " + meds.size()
                                + " (inStock=" + meds.stream().filter(m -> !m.isLowStock() && !m.isOutOfStock()).count()
                                + ", low=" + meds.stream().filter(Medication::isLowStock).count()
                                + ", out=" + meds.stream().filter(Medication::isOutOfStock).count() + ")");
                System.out.println("appointments.json  : " + appts.size()
                                + " (past=" + appts.stream().filter(a -> a.getDate().isBefore(today)).count()
                                + ", today=" + appts.stream().filter(a -> today.equals(a.getDate())).count()
                                + ", future=" + appts.stream().filter(a -> a.getDate().isAfter(today)).count() + ")");
                System.out.println("  Today statuses   : " + f.getReportService().getAppointmentStatsForDate(today));
                System.out.println("queue_entries.json : " + queue.size()
                                + " (WAITING=" + countQueue(queue, QueueStatus.WAITING)
                                + ", CALLED=" + countQueue(queue, QueueStatus.CALLED)
                                + ", IN_CONSULT=" + countQueue(queue, QueueStatus.IN_CONSULTATION)
                                + ", COMPLETED=" + countQueue(queue, QueueStatus.COMPLETED)
                                + ", NO_SHOW=" + countQueue(queue, QueueStatus.NO_SHOW) + ")");
                System.out.println("consultations.json : " + cons.size());
                System.out.println("prescriptions.json : " + rxs.size()
                                + " (PENDING=" + countRx(rxs, PrescriptionStatus.PENDING)
                                + ", DISPENSED=" + countRx(rxs, PrescriptionStatus.DISPENSED)
                                + ", REJECTED=" + countRx(rxs, PrescriptionStatus.REJECTED) + ")");
                System.out.println("invoices.json      : " + invs.size()
                                + " (UNPAID=" + countInv(invs, InvoiceStatus.UNPAID)
                                + ", PARTIAL=" + countInv(invs, InvoiceStatus.PARTIALLY_PAID)
                                + ", PAID=" + countInv(invs, InvoiceStatus.PAID)
                                + ", discounted=" + invs.stream().filter(i -> i.getDiscount() > 0).count() + ")");
                System.out.printf(Locale.US, "  Revenue (month)  : $%.2f | Today: $%.2f | Outstanding: $%.2f%n",
                                f.getReportService().getTotalRevenueBetween(today.withDayOfMonth(1), today),
                                f.getReportService().getTotalRevenueBetween(today, today),
                                f.getReportService().getTotalOutstandingBalance());
                System.out.println("activity_logs.json : " + logs.size());
                System.out.println("Integrity check    : PASSED");
                System.out.println("Reload verification: OK");
        }

        private static long countQueue(List<QueueEntry> list, QueueStatus status) {
                return list.stream().filter(q -> q.getStatus() == status).count();
        }

        private static long countRx(List<Prescription> list, PrescriptionStatus status) {
                return list.stream().filter(r -> r.getStatus() == status).count();
        }

        private static long countInv(List<Invoice> list, InvoiceStatus status) {
                return list.stream().filter(i -> i.getStatus() == status).count();
        }
}

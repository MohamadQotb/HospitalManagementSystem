package org.careflow.hospital.facade;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.exception.InvalidStateTransitionException;
import org.careflow.hospital.exception.UnauthorizedAccessException;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.model.QueueStatus;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.service.auth.ActivityLogService;
import org.careflow.hospital.service.auth.AuthService;
import org.careflow.hospital.service.auth.DepartmentService;
import org.careflow.hospital.service.auth.DoctorService;
import org.careflow.hospital.service.clinical.ClinicalService;
import org.careflow.hospital.service.clinical.ConsultationBuilder;
import org.careflow.hospital.service.finance.BillingService;
import org.careflow.hospital.service.finance.PharmacyService;
import org.careflow.hospital.service.finance.ReportService;
import org.careflow.hospital.service.finance.decorator.BaseConsultationBill;
import org.careflow.hospital.service.finance.decorator.Billable;
import org.careflow.hospital.service.finance.decorator.EmptyBill;
import org.careflow.hospital.service.finance.decorator.LabTestBillDecorator;
import org.careflow.hospital.service.finance.decorator.MedicationBillDecorator;
import org.careflow.hospital.service.reception.AppointmentService;
import org.careflow.hospital.service.reception.PatientService;
import org.careflow.hospital.service.reception.QueueService;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class HospitalFacade {
    private final AuthService authService;
    private final DoctorService doctorService;
    private final DepartmentService departmentService;
    private final ActivityLogService activityLogService;
    private final PatientService patientService;
    private final AppointmentService appointmentService;
    private final QueueService queueService;
    private final ClinicalService clinicalService;
    private final PharmacyService pharmacyService;
    private final BillingService billingService;
    private final ReportService reportService;

    public HospitalFacade(AuthService authService, DoctorService doctorService, DepartmentService departmentService,
                          ActivityLogService activityLogService, PatientService patientService,
                          AppointmentService appointmentService, QueueService queueService,
                          ClinicalService clinicalService, PharmacyService pharmacyService,
                          BillingService billingService, ReportService reportService) {
        this.authService = requireService(authService, "AuthService");
        this.doctorService = requireService(doctorService, "DoctorService");
        this.departmentService = requireService(departmentService, "DepartmentService");
        this.activityLogService = requireService(activityLogService, "ActivityLogService");
        this.patientService = requireService(patientService, "PatientService");
        this.appointmentService = requireService(appointmentService, "AppointmentService");
        this.queueService = requireService(queueService, "QueueService");
        this.clinicalService = requireService(clinicalService, "ClinicalService");
        this.pharmacyService = requireService(pharmacyService, "PharmacyService");
        this.billingService = requireService(billingService, "BillingService");
        this.reportService = requireService(reportService, "ReportService");
    }

    public User login(String username, String password) {
        return authService.login(username, password);
    }

    public void logout() {
        authService.logout();
    }

    public QueueEntry checkInAppointment(String appointmentId, PriorityLevel priority) {
        authService.requireRole(Role.RECEPTIONIST, Role.ADMIN);
        if (priority == null) {
            throw new InvalidOperationException("Queue priority is required.");
        }

        Appointment appointment = appointmentService.getAppointmentById(appointmentId);
        requireAppointmentIsToday(appointment);
        Optional<QueueEntry> existingQueue = findActiveQueueEntry(appointment.getId());
        if (existingQueue.isPresent()) {
            throw new InvalidOperationException("Appointment already has an active queue entry.");
        }

        appointmentService.transitionStatus(appointment.getId(), "CHECK_IN");
        try {
            return queueService.checkInPatient(
                    appointment.getId(),
                    appointment.getPatientId(),
                    appointment.getDoctorId(),
                    priority
            );
        } catch (RuntimeException e) {
            runRollback(e, () -> appointmentService.revertStatus(appointment.getId(), AppointmentStatus.BOOKED));
            throw e;
        }
    }

    public void cancelAppointment(String appointmentId) {
        authService.requireRole(Role.RECEPTIONIST, Role.ADMIN);

        Appointment appointment = appointmentService.getAppointmentById(appointmentId);
        AppointmentStatus previousStatus = appointment.getStatus();
        Optional<QueueEntry> activeQueue = queueService.getQueueEntryByAppointmentId(appointment.getId())
                .filter(entry -> entry.getStatus() == QueueStatus.WAITING
                        || entry.getStatus() == QueueStatus.CALLED);

        appointmentService.cancelAppointment(appointment.getId());
        if (activeQueue.isPresent()) {
            try {
                queueService.removeQueueEntry(activeQueue.get().getId());
            } catch (RuntimeException e) {
                runRollback(e, () -> appointmentService.revertStatus(appointment.getId(), previousStatus));
                throw e;
            }
        }
    }

    public Appointment startConsultation(String appointmentId) {
        authService.requireRole(Role.DOCTOR, Role.ADMIN);

        Appointment appointment = appointmentService.getAppointmentById(appointmentId);
        requireDoctorOwnsAppointment(appointment);
        requireAppointmentIsToday(appointment);

        Optional<QueueEntry> activeQueue = queueService.getQueueEntryByAppointmentId(appointment.getId())
                .filter(entry -> entry.getStatus() == QueueStatus.WAITING
                        || entry.getStatus() == QueueStatus.CALLED);
        if (activeQueue.isPresent() && activeQueue.get().getStatus() != QueueStatus.CALLED) {
            throw new InvalidOperationException(
                    "Patient must be called first before starting consultation (current queue status: "
                            + activeQueue.get().getStatus() + ").");
        }

        appointmentService.transitionStatus(appointment.getId(), "START_CONSULTATION");
        if (activeQueue.isPresent()) {
            try {
                queueService.startConsultation(activeQueue.get().getId());
            } catch (RuntimeException e) {
                runRollback(e, () -> appointmentService.revertStatus(appointment.getId(), AppointmentStatus.CHECKED_IN));
                throw e;
            }
        }
        return appointmentService.getAppointmentById(appointment.getId());
    }

    public void markQueueNoShow(String queueEntryId) {
        authService.requireRole(Role.RECEPTIONIST, Role.ADMIN);

        QueueEntry entry = queueService.getQueueEntryById(queueEntryId);
        Appointment appointment = appointmentService.getAppointmentById(entry.getAppointmentId());

        queueService.handleNoResponse(entry.getId());
        try {
            appointmentService.transitionStatus(appointment.getId(), "NO_SHOW");
        } catch (RuntimeException e) {
            runRollback(e, () -> queueService.restoreStatus(entry.getId(), QueueStatus.CALLED));
            throw e;
        }
    }

    public Consultation completeConsultation(String appointmentId,
                                             ConsultationBuilder builder,
                                             List<PrescriptionItem> rxItems) {
        return completeConsultation(appointmentId, builder, rxItems, Map.of());
    }

    public Consultation completeConsultation(String appointmentId,
                                             ConsultationBuilder builder,
                                             List<PrescriptionItem> rxItems,
                                             Map<String, Double> labTestPrices) {
        authService.requireRole(Role.DOCTOR, Role.ADMIN);
        if (builder == null) {
            throw new InvalidOperationException("Consultation builder is required.");
        }

        Appointment appointment = appointmentService.getAppointmentById(appointmentId);
        requireDoctorOwnsAppointment(appointment);
        requireAppointmentIsToday(appointment);
        if (appointment.getStatus() != AppointmentStatus.IN_PROGRESS) {
            throw new InvalidStateTransitionException(
                    "Appointment must be IN_PROGRESS before completing consultation (current status: "
                            + appointment.getStatus() + ").");
        }

        Doctor doctor = doctorService.getDoctorById(appointment.getDoctorId());
        Consultation preview = builder.build();
        if (!appointment.getId().equals(preview.getAppointmentId())
                || !appointment.getPatientId().equals(preview.getPatientId())
                || !appointment.getDoctorId().equals(preview.getDoctorId())) {
            throw new InvalidOperationException(
                    "Consultation builder details do not match appointment " + appointment.getId() + ".");
        }

        Map<String, Double> normalizedLabPrices = validateAndNormalizeLabPrices(
                preview.getRequestedTests(), labTestPrices);
        validatePrescriptionMedications(rxItems);

        Optional<QueueEntry> activeQueue = findActiveQueueEntry(appointment.getId());
        QueueStatus previousQueueStatus = activeQueue.map(QueueEntry::getStatus).orElse(null);

        Consultation savedConsultation = null;
        Prescription savedPrescription = null;
        boolean appointmentCompleted = false;
        boolean queueCompleted = false;

        try {
            savedConsultation = clinicalService.saveConsultation(builder);
            if (rxItems != null && !rxItems.isEmpty()) {
                savedPrescription = clinicalService.createPrescription(
                        savedConsultation.getId(),
                        savedConsultation.getPatientId(),
                        savedConsultation.getDoctorId(),
                        rxItems
                );
            }

            appointmentService.transitionStatus(appointment.getId(), "COMPLETE");
            appointmentCompleted = true;

            if (activeQueue.isPresent()) {
                queueService.completeQueueEntry(activeQueue.get().getId());
                queueCompleted = true;
            }

            Billable bill = new BaseConsultationBill(doctor);
            for (String testName : savedConsultation.getRequestedTests()) {
                bill = new LabTestBillDecorator(bill, testName, normalizedLabPrices.get(testName));
            }
            billingService.generateInvoice(
                    savedConsultation.getPatientId(),
                    savedConsultation.getId(),
                    bill
            );

            return savedConsultation;
        } catch (RuntimeException e) {
            final Consultation consultationToRollback = savedConsultation;
            final Prescription prescriptionToRollback = savedPrescription;
            final boolean rollbackAppointment = appointmentCompleted;
            final boolean rollbackQueue = queueCompleted;

            if (rollbackQueue && activeQueue.isPresent() && previousQueueStatus != null) {
                runRollback(e, () -> queueService.restoreStatus(activeQueue.get().getId(), previousQueueStatus));
            }
            if (rollbackAppointment) {
                runRollback(e, () -> appointmentService.revertStatus(
                        appointment.getId(), AppointmentStatus.IN_PROGRESS));
            }
            if (prescriptionToRollback != null) {
                runRollback(e, () -> clinicalService.deletePrescription(prescriptionToRollback.getId()));
            }
            if (consultationToRollback != null) {
                runRollback(e, () -> clinicalService.deleteConsultation(consultationToRollback.getId()));
            }
            throw e;
        }
    }

    public Invoice dispensePrescriptionAndBill(String prescriptionId, boolean allowPartial) {
        authService.requireRole(Role.PHARMACIST, Role.ADMIN);
        Prescription prescription = clinicalService.getPrescriptionById(prescriptionId);
        Invoice invoice = billingService.getInvoiceByConsultationId(prescription.getConsultationId())
                .orElseThrow(() -> new InvalidOperationException(
                        "No invoice found for consultation: " + prescription.getConsultationId()));
        return dispensePrescriptionAndBill(prescription.getId(), invoice.getId(), allowPartial);
    }

    public Invoice dispensePrescriptionAndBill(String prescriptionId, String invoiceId, boolean allowPartial) {
        authService.requireRole(Role.PHARMACIST, Role.ADMIN);

        Prescription prescription = clinicalService.getPrescriptionById(prescriptionId);
        Invoice invoice = billingService.getInvoiceById(invoiceId);
        if (!Objects.equals(prescription.getPatientId(), invoice.getPatientId())) {
            throw new InvalidOperationException("Invoice does not belong to the prescription's patient.");
        }
        if (prescription.getConsultationId() != null && invoice.getConsultationId() != null
                && !prescription.getConsultationId().equals(invoice.getConsultationId())) {
            throw new InvalidOperationException("Invoice does not match the prescription's consultation.");
        }

        PharmacyService.DispenseResult dispenseResult =
                pharmacyService.dispensePrescriptionWithResult(prescription.getId(), allowPartial);
        try {
            Billable extraCharges = new MedicationBillDecorator(new EmptyBill(), dispenseResult.getInvoiceItems());
            return billingService.addChargesToInvoice(invoice.getId(), extraCharges);
        } catch (RuntimeException e) {
            runRollback(e, () -> pharmacyService.undoDispense(dispenseResult));
            throw e;
        }
    }

    public void deleteDepartment(String departmentId) {
        authService.requireRole(Role.ADMIN);

        Department department = departmentService.getDepartmentById(departmentId);
        boolean hasLinkedDoctor = doctorService.getAllDoctors().stream()
                .anyMatch(doc -> department.getId().equals(doc.getDepartmentId()));
        if (hasLinkedDoctor) {
            throw new InvalidOperationException(
                    "Cannot delete department " + department.getName() + ": doctors are still assigned to it.");
        }

        boolean hasLinkedAppointment = appointmentService.getAllAppointments().stream()
                .anyMatch(apt -> department.getId().equals(apt.getDepartmentId()));
        if (hasLinkedAppointment) {
            throw new InvalidOperationException(
                    "Cannot delete department " + department.getName() + ": appointments still reference it.");
        }

        departmentService.deleteDepartment(department.getId());
    }

    public void deleteDoctor(String doctorId) {
        authService.requireRole(Role.ADMIN);

        Doctor doctor = doctorService.getDoctorById(doctorId);
        boolean hasAppointments = appointmentService.getAllAppointments().stream()
                .anyMatch(apt -> doctor.getId().equals(apt.getDoctorId()));
        if (hasAppointments) {
            throw new InvalidOperationException(
                    "Cannot delete doctor " + doctor.getFullName()
                            + ": appointments reference this doctor. Deactivate the doctor instead.");
        }

        boolean hasConsultations = clinicalService.getAllConsultations().stream()
                .anyMatch(con -> doctor.getId().equals(con.getDoctorId()));
        if (hasConsultations) {
            throw new InvalidOperationException(
                    "Cannot delete doctor " + doctor.getFullName()
                            + ": consultations reference this doctor. Deactivate the doctor instead.");
        }

        String linkedUserId = doctor.getUserId();
        boolean wasActive = doctor.isActive();
        User currentUser = authService.getCurrentUser();
        boolean shouldDeleteLinkedUser = linkedUserId != null
                && !linkedUserId.isBlank()
                && (currentUser == null || !linkedUserId.equals(currentUser.getId()))
                && authService.getAllUsers().stream()
                        .anyMatch(user -> user != null && linkedUserId.equals(user.getId()));

        doctorService.deleteDoctor(doctor.getId());
        if (shouldDeleteLinkedUser) {
            try {
                authService.deleteUser(linkedUserId);
            } catch (RuntimeException e) {
                runRollback(e, () -> {
                    doctorService.addDoctor(doctor);
                    if (!wasActive) {
                        doctorService.deactivateDoctor(doctor.getId());
                    }
                });
                throw e;
            }
        }
    }

    public Doctor createDoctorWithAccount(User doctorUser, Doctor doctorProfile) {
        authService.requireRole(Role.ADMIN);
        if (doctorUser == null) {
            throw new InvalidOperationException("Doctor user account details are required.");
        }
        if (doctorProfile == null) {
            throw new InvalidOperationException("Doctor profile details are required.");
        }
        if (doctorProfile.getDepartmentId() == null || doctorProfile.getDepartmentId().isBlank()) {
            throw new InvalidOperationException("Department ID is required.");
        }
        departmentService.getDepartmentById(doctorProfile.getDepartmentId());

        doctorUser.setRole(Role.DOCTOR);
        User createdUser = authService.createUser(doctorUser);
        try {
            doctorProfile.setUserId(createdUser.getId());
            return doctorService.addDoctor(doctorProfile);
        } catch (RuntimeException e) {
            runRollback(e, () -> authService.deleteUser(createdUser.getId()));
            throw e;
        }
    }

    public AuthService getAuthService() { return authService; }
    public DoctorService getDoctorService() { return doctorService; }
    public DepartmentService getDepartmentService() { return departmentService; }
    public PatientService getPatientService() { return patientService; }
    public AppointmentService getAppointmentService() { return appointmentService; }
    public QueueService getQueueService() { return queueService; }
    public ClinicalService getClinicalService() { return clinicalService; }
    public PharmacyService getPharmacyService() { return pharmacyService; }
    public BillingService getBillingService() { return billingService; }
    public ReportService getReportService() { return reportService; }
    public ActivityLogService getActivityLogService() { return activityLogService; }

    private void requireAppointmentIsToday(Appointment appointment) {
        LocalDate today = LocalDate.now();
        if (appointment.getDate() == null || !appointment.getDate().equals(today)) {
            throw new InvalidOperationException(
                    "Only today's appointments (" + today + ") can be checked in or started "
                            + "(scheduled: " + (appointment.getDate() != null ? appointment.getDate() : "none")
                            + "). Please reschedule the appointment to today first.");
        }
    }

    private void requireDoctorOwnsAppointment(Appointment appointment) {
        User currentUser = authService.getCurrentUser();
        if (currentUser != null && currentUser.getRole() == Role.DOCTOR) {
            Doctor loggedInDoctor = doctorService.getDoctorByUserId(currentUser.getId());
            if (!loggedInDoctor.getId().equals(appointment.getDoctorId())) {
                throw new UnauthorizedAccessException("Doctors can only access their own appointments.");
            }
        }
    }

    private Optional<QueueEntry> findActiveQueueEntry(String appointmentId) {
        return queueService.getQueueEntryByAppointmentId(appointmentId)
                .filter(entry -> entry.getStatus() == QueueStatus.WAITING
                        || entry.getStatus() == QueueStatus.CALLED
                        || entry.getStatus() == QueueStatus.IN_CONSULTATION);
    }

    private Map<String, Double> validateAndNormalizeLabPrices(List<String> requestedTests,
                                                              Map<String, Double> labTestPrices) {
        Map<String, Double> normalized = new LinkedHashMap<>();
        if (labTestPrices != null) {
            for (Map.Entry<String, Double> entry : labTestPrices.entrySet()) {
                String rawName = entry.getKey();
                Double price = entry.getValue();
                if (rawName == null || rawName.isBlank()) {
                    throw new InvalidOperationException("Lab test name in price map cannot be empty.");
                }
                if (price == null || Double.isNaN(price) || Double.isInfinite(price) || price < 0.0) {
                    throw new InvalidOperationException("Invalid price for lab test: " + rawName.trim());
                }
                normalized.put(rawName.trim(), price);
            }
        }

        if (requestedTests != null) {
            for (String test : requestedTests) {
                String trimmed = test != null ? test.trim() : "";
                if (trimmed.isEmpty() || !normalized.containsKey(trimmed)) {
                    throw new InvalidOperationException("Missing price for requested lab test: " + test);
                }
            }
        }
        return normalized;
    }

    private void validatePrescriptionMedications(List<PrescriptionItem> rxItems) {
        if (rxItems == null || rxItems.isEmpty()) {
            return;
        }
        for (PrescriptionItem item : rxItems) {
            if (item == null) {
                throw new InvalidOperationException("Prescription item cannot be null.");
            }
            pharmacyService.getMedicationById(item.getMedicationId());
        }
    }

    private void runRollback(RuntimeException primary, Runnable rollbackAction) {
        try {
            rollbackAction.run();
        } catch (RuntimeException rollbackFailure) {
            primary.addSuppressed(rollbackFailure);
        }
    }

    private static <T> T requireService(T service, String name) {
        if (service == null) {
            throw new InvalidOperationException(name + " must not be null.");
        }
        return service;
    }
}

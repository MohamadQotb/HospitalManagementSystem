package org.careflow.hospital;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.model.User;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.repository.FileRepository;
import org.careflow.hospital.service.auth.ActivityLogService;
import org.careflow.hospital.service.auth.AuthService;
import org.careflow.hospital.service.auth.DepartmentService;
import org.careflow.hospital.service.auth.DoctorService;
import org.careflow.hospital.service.clinical.ClinicalService;
import org.careflow.hospital.service.finance.BillingService;
import org.careflow.hospital.service.finance.PharmacyService;
import org.careflow.hospital.service.finance.ReportService;
import org.careflow.hospital.service.reception.AppointmentService;
import org.careflow.hospital.service.reception.PatientService;
import org.careflow.hospital.service.reception.QueueService;
import org.careflow.hospital.service.reception.strategy.PriorityQueueStrategy;
import org.careflow.hospital.service.reception.strategy.QueueOrderingStrategy;

import java.nio.file.Path;

/**
 * Composition root that wires file repositories, observer subscriptions, default strategy,
 * all domain services, and {@link HospitalFacade}. Instance-based (non-Singleton).
 */
public final class AppContext {
    private static final Path DEFAULT_DATA_DIRECTORY = Path.of("data");

    private final Path dataDirectory;
    private final EventPublisher eventPublisher;
    private final HospitalFacade facade;

    private AppContext(Path dataDirectory, EventPublisher eventPublisher, HospitalFacade facade) {
        this.dataDirectory = dataDirectory;
        this.eventPublisher = eventPublisher;
        this.facade = facade;
    }

    public static AppContext create() {
        return create(DEFAULT_DATA_DIRECTORY, new PriorityQueueStrategy());
    }

    public static AppContext create(Path dataDirectory) {
        return create(dataDirectory, new PriorityQueueStrategy());
    }

    public static AppContext create(Path dataDirectory, QueueOrderingStrategy defaultQueueStrategy) {
        if (dataDirectory == null) {
            throw new InvalidOperationException("Data directory must not be null.");
        }
        if (defaultQueueStrategy == null) {
            throw new InvalidOperationException("Default queue ordering strategy must not be null.");
        }

        DataRepository<User> userRepo = new FileRepository<>(file(dataDirectory, "users.json"), User.class);
        DataRepository<Department> departmentRepo = new FileRepository<>(file(dataDirectory, "departments.json"), Department.class);
        DataRepository<Doctor> doctorRepo = new FileRepository<>(file(dataDirectory, "doctors.json"), Doctor.class);
        DataRepository<ActivityLog> activityLogRepo = new FileRepository<>(file(dataDirectory, "activity_logs.json"), ActivityLog.class);
        DataRepository<Patient> patientRepo = new FileRepository<>(file(dataDirectory, "patients.json"), Patient.class);
        DataRepository<Appointment> appointmentRepo = new FileRepository<>(file(dataDirectory, "appointments.json"), Appointment.class);
        DataRepository<QueueEntry> queueRepo = new FileRepository<>(file(dataDirectory, "queue_entries.json"), QueueEntry.class);
        DataRepository<Consultation> consultationRepo = new FileRepository<>(file(dataDirectory, "consultations.json"), Consultation.class);
        DataRepository<Prescription> prescriptionRepo = new FileRepository<>(file(dataDirectory, "prescriptions.json"), Prescription.class);
        DataRepository<Medication> medicationRepo = new FileRepository<>(file(dataDirectory, "medications.json"), Medication.class);
        DataRepository<Invoice> invoiceRepo = new FileRepository<>(file(dataDirectory, "invoices.json"), Invoice.class);

        EventPublisher eventPublisher = new EventPublisher();

        AuthService authService = new AuthService(userRepo);
        DepartmentService departmentService = new DepartmentService(departmentRepo);
        DoctorService doctorService = new DoctorService(doctorRepo, departmentService, userRepo);
        ActivityLogService activityLogService = new ActivityLogService(activityLogRepo);
        eventPublisher.subscribe(activityLogService);

        PatientService patientService = new PatientService(patientRepo, eventPublisher);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepo, patientService, doctorService, eventPublisher);
        QueueService queueService = new QueueService(queueRepo, eventPublisher, defaultQueueStrategy);

        ClinicalService clinicalService = new ClinicalService(consultationRepo, prescriptionRepo, eventPublisher);
        PharmacyService pharmacyService = new PharmacyService(medicationRepo, prescriptionRepo, eventPublisher);
        BillingService billingService = new BillingService(invoiceRepo, eventPublisher);
        ReportService reportService = new ReportService(
                patientRepo, appointmentRepo, queueRepo, consultationRepo, invoiceRepo,
                pharmacyService, activityLogService);

        HospitalFacade facade = new HospitalFacade(
                authService, doctorService, departmentService, activityLogService,
                patientService, appointmentService, queueService,
                clinicalService, pharmacyService, billingService, reportService);

        return new AppContext(dataDirectory, eventPublisher, facade);
    }

    private static String file(Path dataDirectory, String filename) {
        return dataDirectory.resolve(filename).toString();
    }

    public Path getDataDirectory() {
        return dataDirectory;
    }

    public EventPublisher getEventPublisher() {
        return eventPublisher;
    }

    public HospitalFacade getFacade() {
        return facade;
    }
}

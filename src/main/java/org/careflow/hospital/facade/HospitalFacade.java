package org.careflow.hospital.facade;

import org.careflow.hospital.model.*;
import org.careflow.hospital.service.auth.*;
import org.careflow.hospital.service.clinical.*;
import org.careflow.hospital.service.finance.*;
import org.careflow.hospital.service.reception.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class HospitalFacade {
    private final AuthService authService;
    private final DoctorService doctorService;
    private final DepartmentService departmentService;
    private final ActivityLogService activityLogService;
    private final PatientService patientService;
    private final AppointmentService appointmentService;
    private final QueueService queueService;
    private final ConsultationService consultationService;
    private final PharmacyService pharmacyService;
    private final BillingService billingService;
    private final ReportService reportService;

    public HospitalFacade(AuthService authService, DoctorService doctorService, DepartmentService departmentService,
                          ActivityLogService activityLogService, PatientService patientService,
                          AppointmentService appointmentService, QueueService queueService,
                          ConsultationService consultationService, PharmacyService pharmacyService,
                          BillingService billingService, ReportService reportService) {
        this.authService = authService;
        this.doctorService = doctorService;
        this.departmentService = departmentService;
        this.activityLogService = activityLogService;
        this.patientService = patientService;
        this.appointmentService = appointmentService;
        this.queueService = queueService;
        this.consultationService = consultationService;
        this.pharmacyService = pharmacyService;
        this.billingService = billingService;
        this.reportService = reportService;
    }

    // أمثلة على العمليات المجمعة (Orchestration + Role Checks):
    public User login(String username, String password) {
        return authService.login(username, password);
    }

    public QueueEntry checkInAppointment(String appointmentId, PriorityLevel priority) {
        authService.requireRole(Role.RECEPTIONIST, Role.ADMIN);
        // TODO: غير حالة الميعاد لـ CHECKED_IN ودخل المريض الطابور[cite: 4, 5]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public Consultation completeConsultation(String appointmentId, ConsultationBuilder builder, List<PrescriptionItem> rxItems) {
        authService.requireRole(Role.DOCTOR, Role.ADMIN);
        // TODO: 1) ابني واحفظ الكشف 2) لو فيه أدوية اعمل Prescription 3) اقفل الميعاد COMPLETED 4) ولد فاتورة مبدئية بسعر الكشف[cite: 4, 6, 7, 8]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public void dispensePrescriptionAndBill(String prescriptionId, String invoiceId, boolean allowPartial) {
        authService.requireRole(Role.PHARMACIST, Role.ADMIN);
        // TODO: اصرف الدوا من الصيدلية وضيف تمنه على فاتورة المريض[cite: 7, 8]
    }

    // Getters للـ Services لو شاشة معينة احتاجت عمليات قراءة/عرض مباشرة
    public AuthService getAuthService() { return authService; }
    public DoctorService getDoctorService() { return doctorService; }
    public DepartmentService getDepartmentService() { return departmentService; }
    public PatientService getPatientService() { return patientService; }
    public AppointmentService getAppointmentService() { return appointmentService; }
    public QueueService getQueueService() { return queueService; }
    public ConsultationService getConsultationService() { return consultationService; }
    public PharmacyService getPharmacyService() { return pharmacyService; }
    public BillingService getBillingService() { return billingService; }
    public ReportService getReportService() { return reportService; }
    public ActivityLogService getActivityLogService() { return activityLogService; }
}
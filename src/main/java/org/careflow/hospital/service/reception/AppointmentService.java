package org.careflow.hospital.service.reception;

import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.service.auth.DoctorService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class AppointmentService {
    private final DataRepository<Appointment> appointmentRepo;
    private final PatientService patientService;
    private final DoctorService doctorService;
    private final EventPublisher eventPublisher;

    public AppointmentService(DataRepository<Appointment> appointmentRepo, PatientService patientService,
                              DoctorService doctorService, EventPublisher eventPublisher) {
        this.appointmentRepo = appointmentRepo;
        this.patientService = patientService;
        this.doctorService = doctorService;
        this.eventPublisher = eventPublisher;
    }

    public Appointment bookAppointment(String patientId, String doctorId, LocalDate date, LocalTime slot, String notes) {
        // TODO: اتأكد إن المريض موجود والدكتور active، وإن الميعاد جوه شيفت الدكتور ومش محجوز لحد تاني، ثم احفظ وانشر حدث[cite: 3, 4, 11]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public void rescheduleAppointment(String appointmentId, LocalDate newDate, LocalTime newSlot) { /* TODO */ }
    public void cancelAppointment(String appointmentId) { /* TODO: استخدم State Pattern لمنع إلغاء ميعاد COMPLETED */ }
    public void transitionStatus(String appointmentId, String action) { /* TODO: delegate to AppointmentState */ }
    public List<LocalTime> getAvailableSlots(String doctorId, LocalDate date) { /* TODO: اطرح المحجوز من generateDailySlots */ return null; }
    public List<Appointment> getDoctorSchedule(String doctorId, LocalDate date) { /* TODO */ return null; }
}
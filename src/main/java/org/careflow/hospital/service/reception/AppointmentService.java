package org.careflow.hospital.service.reception;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.service.auth.DoctorService;
import org.careflow.hospital.service.reception.state.AppointmentState;
import org.careflow.hospital.service.reception.state.BookedState;
import org.careflow.hospital.service.reception.state.CancelledState;
import org.careflow.hospital.service.reception.state.CheckedInState;
import org.careflow.hospital.service.reception.state.CompletedState;
import org.careflow.hospital.service.reception.state.InProgressState;
import org.careflow.hospital.service.reception.state.NoShowState;
import org.careflow.hospital.util.IdGenerator;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class AppointmentService {
    private static final String APPOINTMENT_ID_PREFIX = "APT";

    private final DataRepository<Appointment> appointmentRepo;
    private final PatientService patientService;
    private final DoctorService doctorService;
    private final EventPublisher eventPublisher;

    public AppointmentService(DataRepository<Appointment> appointmentRepo, PatientService patientService,
                              DoctorService doctorService, EventPublisher eventPublisher) {
        this.appointmentRepo = Objects.requireNonNull(appointmentRepo, "appointmentRepo must not be null");
        this.patientService = Objects.requireNonNull(patientService, "patientService must not be null");
        this.doctorService = Objects.requireNonNull(doctorService, "doctorService must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
    }

    public Appointment bookAppointment(String patientId, String doctorId, LocalDate date, LocalTime slot, String notes) {
        Patient patient = patientService.getPatientById(patientId);
        if (!patient.isActive()) {
            throw new InvalidOperationException("Cannot book an appointment for an inactive patient.");
        }
        Doctor doctor = getActiveDoctor(doctorId);
        validateDateAndSlot(date, slot);
        if (!doctorService.generateDailySlots(doctor.getId(), date).contains(slot)) {
            throw new InvalidOperationException("The requested time is not an available slot for this doctor.");
        }
        ensureSlotAvailable(doctor.getId(), date, slot, null);

        Appointment appointment = new Appointment(
                IdGenerator.nextId(APPOINTMENT_ID_PREFIX, appointmentRepo.findAll()), patient.getId(), doctor.getId(),
                doctor.getDepartmentId(), date, slot, notes);
        appointmentRepo.save(appointment);
        publishAppointmentUpdate(EventType.APPOINTMENT_BOOKED, "Appointment booked.", appointment);
        return appointment;
    }

    public void rescheduleAppointment(String appointmentId, LocalDate newDate, LocalTime newSlot) {
        Appointment appointment = getAppointmentById(appointmentId);
        if (appointment.getStatus() != AppointmentStatus.BOOKED) {
            throw new InvalidOperationException("Only booked appointments can be rescheduled.");
        }
        Doctor doctor = getActiveDoctor(appointment.getDoctorId());
        validateDateAndSlot(newDate, newSlot);
        if (!doctorService.generateDailySlots(doctor.getId(), newDate).contains(newSlot)) {
            throw new InvalidOperationException("The requested time is not an available slot for this doctor.");
        }
        ensureSlotAvailable(doctor.getId(), newDate, newSlot, appointment.getId());

        appointment.setDate(newDate);
        appointment.setTimeSlot(newSlot);
        appointmentRepo.save(appointment);
        publishAppointmentUpdate(EventType.APPOINTMENT_UPDATED, "Appointment rescheduled.", appointment);
    }

    public void cancelAppointment(String appointmentId) {
        transition(appointmentId, "cancel");
    }

    public void transitionStatus(String appointmentId, String action) {
        transition(appointmentId, action);
    }

    public List<LocalTime> getAvailableSlots(String doctorId, LocalDate date) {
        if (date == null) {
            throw new InvalidOperationException("Date is required to find available slots.");
        }
        if (date.isBefore(LocalDate.now())) {
            return List.of();
        }
        Doctor doctor = doctorService.getDoctorById(doctorId);
        List<LocalTime> occupied = appointmentRepo.findAll().stream()
                .filter(appointment -> Objects.equals(appointment.getDoctorId(), doctor.getId()))
                .filter(appointment -> Objects.equals(appointment.getDate(), date))
                .filter(this::occupiesSlot)
                .map(Appointment::getTimeSlot)
                .filter(Objects::nonNull)
                .toList();
        boolean isToday = date.equals(LocalDate.now());
        LocalTime now = LocalTime.now();
        return doctorService.generateDailySlots(doctor.getId(), date).stream()
                .filter(slot -> !occupied.contains(slot))
                .filter(slot -> !isToday || slot.isAfter(now))
                .toList();
    }

    public List<Appointment> getAllAppointments() {
        return appointmentRepo.findAll();
    }

    public List<Appointment> getAppointmentsByDate(LocalDate date) {
        if (date == null) {
            throw new InvalidOperationException("Date is required to get appointments.");
        }
        return appointmentRepo.findAll().stream()
                .filter(appointment -> date.equals(appointment.getDate()))
                .toList();
    }

    public List<Appointment> getAppointmentsByPatient(String patientId) {
        if (isBlank(patientId)) {
            throw new InvalidOperationException("Patient ID is required.");
        }
        String normalizedPatientId = patientId.trim();
        return appointmentRepo.findAll().stream()
                .filter(appointment -> normalizedPatientId.equals(appointment.getPatientId()))
                .toList();
    }

    public void revertStatus(String appointmentId, AppointmentStatus status) {
        if (status == null) {
            throw new InvalidOperationException("Appointment status is required.");
        }
        Appointment appointment = getAppointmentById(appointmentId);
        appointment.setStatus(status);
        appointmentRepo.save(appointment);
    }

    public List<Appointment> getDoctorSchedule(String doctorId, LocalDate date) {
        if (date == null) {
            throw new InvalidOperationException("Date is required to get the doctor schedule.");
        }
        String normalizedDoctorId = doctorService.getDoctorById(doctorId).getId();
        return appointmentRepo.findAll().stream()
                .filter(appointment -> Objects.equals(appointment.getDoctorId(), normalizedDoctorId))
                .filter(appointment -> Objects.equals(appointment.getDate(), date))
                .toList();
    }

    private void transition(String appointmentId, String action) {
        Appointment appointment = getAppointmentById(appointmentId);
        AppointmentStatus previousStatus = appointment.getStatus();
        AppointmentState state = stateFor(previousStatus);
        if (action == null) {
            throw new InvalidOperationException("Appointment action is required.");
        }
        switch (action.trim().replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT)) {
            case "CHECKIN", "CHECK_IN" -> state.checkIn(appointment);
            case "STARTCONSULTATION", "START_CONSULTATION" -> state.startConsultation(appointment);
            case "COMPLETE" -> state.complete(appointment);
            case "CANCEL" -> state.cancel(appointment);
            case "MARKNOSHOW", "MARK_NO_SHOW", "NO_SHOW" -> state.markNoShow(appointment);
            default -> throw new InvalidOperationException("Unknown appointment action: " + action);
        }
        try {
            appointmentRepo.save(appointment);
        } catch (RuntimeException e) {
            appointment.setStatus(previousStatus);
            throw e;
        }
        publishAppointmentUpdate(EventType.APPOINTMENT_UPDATED,
                "Appointment status changed to " + appointment.getStatus() + ".", appointment);
    }

    private AppointmentState stateFor(AppointmentStatus status) {
        if (status == null) {
            throw new InvalidOperationException("Appointment has no status.");
        }
        return switch (status) {
            case BOOKED -> new BookedState();
            case CHECKED_IN -> new CheckedInState();
            case IN_PROGRESS -> new InProgressState();
            case COMPLETED -> new CompletedState();
            case CANCELLED -> new CancelledState();
            case NO_SHOW -> new NoShowState();
        };
    }

    public Appointment getAppointmentById(String appointmentId) {
        if (isBlank(appointmentId)) {
            throw new InvalidOperationException("Appointment ID is required.");
        }
        String id = appointmentId.trim();
        return appointmentRepo.findById(id)
                .orElseThrow(() -> new InvalidOperationException("Appointment not found: " + id));
    }

    private Doctor getActiveDoctor(String doctorId) {
        Doctor doctor = doctorService.getDoctorById(doctorId);
        if (!doctor.isActive()) {
            throw new InvalidOperationException("Doctor is not active.");
        }
        return doctor;
    }

    private void validateDateAndSlot(LocalDate date, LocalTime slot) {
        if (date == null || slot == null) {
            throw new InvalidOperationException("Appointment date and time are required.");
        }
        if (date.isBefore(LocalDate.now()) || (date.equals(LocalDate.now()) && !slot.isAfter(LocalTime.now()))) {
            throw new InvalidOperationException("Appointment date and time must be in the future.");
        }
    }

    private void ensureSlotAvailable(String doctorId, LocalDate date, LocalTime slot, String excludedAppointmentId) {
        boolean taken = appointmentRepo.findAll().stream()
                .filter(appointment -> Objects.equals(appointment.getDoctorId(), doctorId))
                .filter(appointment -> Objects.equals(appointment.getDate(), date))
                .filter(appointment -> Objects.equals(appointment.getTimeSlot(), slot))
                .filter(this::occupiesSlot)
                .anyMatch(appointment -> !Objects.equals(appointment.getId(), excludedAppointmentId));
        if (taken) {
            throw new InvalidOperationException("The requested appointment slot is already booked.");
        }
    }

    private boolean occupiesSlot(Appointment appointment) {
        return appointment.getStatus() != AppointmentStatus.CANCELLED
                && appointment.getStatus() != AppointmentStatus.NO_SHOW;
    }

    private void publishAppointmentUpdate(EventType type, String message, Appointment appointment) {
        eventPublisher.publish(new HospitalEvent(type, message, appointment.getId()));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
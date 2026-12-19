package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.util.IdGenerator;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages doctor profiles, department/user associations, and daily appointment slot generation.
 */
public class DoctorService {
    private static final String DOCTOR_ID_PREFIX = "DOC";

    private final DataRepository<Doctor> doctorRepo;
    private final DepartmentService departmentService;
    private final DataRepository<User> userRepo;

    public DoctorService(DataRepository<Doctor> doctorRepo,
                         DepartmentService departmentService,
                         DataRepository<User> userRepo) {
        if (doctorRepo == null) {
            throw new InvalidOperationException("Doctor repository must not be null.");
        }
        if (departmentService == null) {
            throw new InvalidOperationException("Department service must not be null.");
        }
        if (userRepo == null) {
            throw new InvalidOperationException("User repository must not be null.");
        }
        this.doctorRepo = doctorRepo;
        this.departmentService = departmentService;
        this.userRepo = userRepo;
    }

    public Doctor addDoctor(Doctor doctor) {
        validateDoctorFields(doctor, null);

        List<Doctor> existingDoctors = doctorRepo.findAll();
        if (isBlank(doctor.getId())) {
            doctor.setId(IdGenerator.nextId(DOCTOR_ID_PREFIX, existingDoctors));
        } else {
            String trimmedId = doctor.getId().trim();
            if (doctorRepo.findById(trimmedId).isPresent()) {
                throw new InvalidOperationException("Doctor ID already exists: " + trimmedId);
            }
            doctor.setId(trimmedId);
        }

        doctor.setActive(true);
        doctorRepo.save(doctor);
        return doctor;
    }

    public void updateDoctor(Doctor doctor) {
        if (doctor == null || isBlank(doctor.getId())) {
            throw new InvalidOperationException("Doctor and doctor ID are required for update.");
        }

        Doctor existing = getDoctorById(doctor.getId());
        validateDoctorFields(doctor, existing.getId());

        doctor.setId(existing.getId());
        // Preserve existing activation status so updates cannot accidentally deactivate a doctor.
        doctor.setActive(existing.isActive());
        doctorRepo.save(doctor);
    }

    public void deactivateDoctor(String doctorId) {
        Doctor doctor = getDoctorById(doctorId);
        if (!doctor.isActive()) {
            throw new InvalidOperationException("Doctor is already deactivated.");
        }
        doctor.setActive(false);
        doctorRepo.save(doctor);
    }

    public void activateDoctor(String doctorId) {
        Doctor doctor = getDoctorById(doctorId);
        if (doctor.isActive()) {
            throw new InvalidOperationException("Doctor is already active.");
        }
        doctor.setActive(true);
        doctorRepo.save(doctor);
    }

    public void deleteDoctor(String doctorId) {
        Doctor existing = getDoctorById(doctorId);
        doctorRepo.deleteById(existing.getId());
    }

    public Doctor getDoctorById(String doctorId) {
        if (isBlank(doctorId)) {
            throw new InvalidOperationException("Doctor ID is required.");
        }
        return doctorRepo.findById(doctorId.trim())
                .orElseThrow(() -> new InvalidOperationException("Doctor not found: " + doctorId));
    }

    public Doctor getDoctorByUserId(String userId) {
        if (isBlank(userId)) {
            throw new InvalidOperationException("User ID is required.");
        }
        String normalizedUserId = userId.trim();
        return doctorRepo.findAll().stream()
                .filter(doc -> doc.getUserId() != null && doc.getUserId().trim().equals(normalizedUserId))
                .findFirst()
                .orElseThrow(() -> new InvalidOperationException("No doctor linked to user: " + userId));
    }

    public List<Doctor> getAllDoctors() {
        return doctorRepo.findAll();
    }

    public List<Doctor> getDoctorsByDepartment(String departmentId) {
        if (isBlank(departmentId)) {
            throw new InvalidOperationException("Department ID is required.");
        }
        String normalizedDeptId = departmentService.getDepartmentById(departmentId).getId();
        return doctorRepo.findAll().stream()
                .filter(doc -> doc.isActive()
                        && doc.getDepartmentId() != null
                        && doc.getDepartmentId().trim().equals(normalizedDeptId))
                .toList();
    }

    public List<LocalTime> generateDailySlots(String doctorId, LocalDate date) {
        if (date == null) {
            throw new InvalidOperationException("Date is required to generate slots.");
        }

        Doctor doctor = getDoctorById(doctorId);
        if (!doctor.isActive()) {
            return Collections.emptyList();
        }
        if (doctor.getWorkingDays() == null || !doctor.getWorkingDays().contains(date.getDayOfWeek())) {
            return Collections.emptyList();
        }

        LocalTime shiftStart = doctor.getShiftStart();
        LocalTime shiftEnd = doctor.getShiftEnd();
        int duration = doctor.getSlotDurationMinutes();
        if (shiftStart == null || shiftEnd == null || !shiftEnd.isAfter(shiftStart) || duration <= 0) {
            return Collections.emptyList();
        }

        List<LocalTime> slots = new ArrayList<>();
        LocalTime current = shiftStart;
        // Use remaining minutes to avoid midnight wrap-around when adding duration.
        while (ChronoUnit.MINUTES.between(current, shiftEnd) >= duration) {
            slots.add(current);
            current = current.plusMinutes(duration);
        }
        return slots;
    }

    private void validateDoctorFields(Doctor doctor, String excludeDoctorId) {
        if (doctor == null) {
            throw new InvalidOperationException("Doctor details must not be null.");
        }
        if (isBlank(doctor.getFullName())) {
            throw new InvalidOperationException("Doctor full name is required.");
        }
        if (isBlank(doctor.getPhone())) {
            throw new InvalidOperationException("Doctor phone is required.");
        }
        if (isBlank(doctor.getSpecialty())) {
            throw new InvalidOperationException("Doctor specialty is required.");
        }
        if (isBlank(doctor.getDepartmentId())) {
            throw new InvalidOperationException("Department ID is required.");
        }
        if (isBlank(doctor.getUserId())) {
            throw new InvalidOperationException("User ID is required.");
        }

        String normalizedDeptId = departmentService.getDepartmentById(doctor.getDepartmentId()).getId();
        String normalizedUserId = doctor.getUserId().trim();

        User linkedUser = userRepo.findById(normalizedUserId)
                .orElseThrow(() -> new InvalidOperationException("Linked user not found: " + normalizedUserId));
        if (!linkedUser.isActive()) {
            throw new InvalidOperationException("Linked user account is deactivated.");
        }
        if (linkedUser.getRole() != Role.DOCTOR) {
            throw new InvalidOperationException("Linked user must have role DOCTOR.");
        }

        boolean userAlreadyLinked = doctorRepo.findAll().stream()
                .anyMatch(other -> other.getId() != null
                        && !other.getId().equals(excludeDoctorId)
                        && other.getUserId() != null
                        && other.getUserId().trim().equals(normalizedUserId));
        if (userAlreadyLinked) {
            throw new InvalidOperationException("User is already linked to another doctor: " + normalizedUserId);
        }

        if (doctor.getWorkingDays() == null || doctor.getWorkingDays().isEmpty()) {
            throw new InvalidOperationException("Doctor must have at least one working day.");
        }
        if (doctor.getShiftStart() == null || doctor.getShiftEnd() == null) {
            throw new InvalidOperationException("Shift start and shift end times are required.");
        }
        if (!doctor.getShiftEnd().isAfter(doctor.getShiftStart())) {
            throw new InvalidOperationException("Shift end time must be after shift start time.");
        }
        if (doctor.getSlotDurationMinutes() <= 0) {
            throw new InvalidOperationException("Slot duration must be greater than zero.");
        }
        if (doctor.getConsultationFee() < 0) {
            throw new InvalidOperationException("Consultation fee cannot be negative.");
        }

        doctor.setFullName(doctor.getFullName().trim());
        doctor.setPhone(doctor.getPhone().trim());
        doctor.setSpecialty(doctor.getSpecialty().trim());
        doctor.setDepartmentId(normalizedDeptId);
        doctor.setUserId(normalizedUserId);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

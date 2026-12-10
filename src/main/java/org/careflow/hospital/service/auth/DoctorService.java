package org.careflow.hospital.service.auth;

import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.repository.DataRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class DoctorService {
    private final DataRepository<Doctor> doctorRepo;

    public DoctorService(DataRepository<Doctor> doctorRepo) {
        this.doctorRepo = doctorRepo;
    }

    public Doctor addDoctor(Doctor doctor) { /* TODO: validate & save */ return null; }
    public void updateDoctor(Doctor doctor) { /* TODO: validate & save */ }
    public void deactivateDoctor(String doctorId) { /* TODO: set active = false & save */ }
    public Doctor getDoctorById(String doctorId) { /* TODO: findById or throw InvalidOperationException */ return null; }
    public List<Doctor> getDoctorsByDepartment(String departmentId) { /* TODO: filter active doctors */ return null; }

    public List<LocalTime> generateDailySlots(String doctorId, LocalDate date) {
        // TODO: لو اليوم مش ضمن workingDays رجع ليستة فاضية، غير كده قسم الوقت من shiftStart لـ shiftEnd حسب slotDurationMinutes
        throw new UnsupportedOperationException("Not implemented yet");
    }
}
package org.careflow.hospital.service.reception;

import org.careflow.hospital.model.Patient;
import org.careflow.hospital.repository.DataRepository;
import java.util.List;

public class PatientService {
    private final DataRepository<Patient> patientRepo;

    public PatientService(DataRepository<Patient> patientRepo) {
        this.patientRepo = patientRepo;
    }

    public Patient registerPatient(Patient patient) {
        // TODO: تحقق من صحة البيانات ومنع تكرار رقم التليفون، ولد ID زي P-1001 واحفظ[cite: 3]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public void updatePatient(Patient patient) { /* TODO */ }
    public Patient getPatientById(String id) { /* TODO: find or throw InvalidOperationException */ return null; }
    public List<Patient> searchPatients(String keyword) { /* TODO: search by ID, name, or phone */ return null; }
    public List<Patient> getAllPatients() { return patientRepo.findAll(); }
}
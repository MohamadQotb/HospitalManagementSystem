package org.careflow.hospital.service.clinical;

import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.repository.DataRepository;
import java.util.List;

public class ConsultationService {
    private final DataRepository<Consultation> consultationRepo;
    private final DataRepository<Prescription> prescriptionRepo;

    public ConsultationService(DataRepository<Consultation> consultationRepo, DataRepository<Prescription> prescriptionRepo) {
        this.consultationRepo = consultationRepo;
        this.prescriptionRepo = prescriptionRepo;
    }

    public Consultation saveConsultation(Consultation consultation) {
        // TODO: احفظ الكشف في consultationRepo
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public Prescription createPrescription(String consultationId, String patientId, String doctorId, List<PrescriptionItem> items) {
        // TODO: اتأكد إن الروشتة فيها دواء واحد على الأقل، ولد ID واحفظها بحالة PENDING[cite: 7]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public List<Consultation> getPatientMedicalHistory(String patientId) { /* TODO: filter by patientId */ return null; }
    public List<Prescription> getPatientPrescriptions(String patientId) { /* TODO: filter by patientId */ return null; }
    public Prescription getPrescriptionById(String id) { /* TODO */ return null; }
    public void updatePrescription(Prescription prescription) { prescriptionRepo.save(prescription); }
}
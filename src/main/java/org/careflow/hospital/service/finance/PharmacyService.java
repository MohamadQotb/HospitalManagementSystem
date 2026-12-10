package org.careflow.hospital.service.finance;

import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.repository.DataRepository;
import java.util.List;

public class PharmacyService {
    private final DataRepository<Medication> medicationRepo;
    private final DataRepository<Prescription> prescriptionRepo;
    private final EventPublisher eventPublisher;

    public PharmacyService(DataRepository<Medication> medicationRepo, DataRepository<Prescription> prescriptionRepo, EventPublisher eventPublisher) {
        this.medicationRepo = medicationRepo;
        this.prescriptionRepo = prescriptionRepo;
        this.eventPublisher = eventPublisher;
    }

    public Medication addOrRestockMedication(Medication med) { /* TODO: save & validate */ return null; }

    public double dispensePrescription(String prescriptionId, boolean allowPartial) {
        // TODO: افحص المخزون لكل دواء؛ لو ناقص ومش مسموح بالصرف الجزئي ارمي InsufficientStockException،
        // استخدم DispenseMedicationCommand للخصم، ولو وصل لـ reorderLevel انشر LOW_STOCK_ALERT، ورجع تكلفة الأدوية المصروفة[cite: 7, 11]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public List<Prescription> getPendingPrescriptions() { /* TODO */ return null; }
    public List<Medication> getLowStockMedications() { /* TODO */ return null; }
    public List<Medication> getAllMedications() { return medicationRepo.findAll(); }
}
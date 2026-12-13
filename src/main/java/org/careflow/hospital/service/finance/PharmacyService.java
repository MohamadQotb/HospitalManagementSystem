package org.careflow.hospital.service.finance;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.repository.DataRepository;
import java.util.List;
import java.util.Optional;

public class PharmacyService {
    private final DataRepository<Medication> medicationRepo;
    private final DataRepository<Prescription> prescriptionRepo;
    private final EventPublisher eventPublisher;

    public PharmacyService(DataRepository<Medication> medicationRepo, DataRepository<Prescription> prescriptionRepo, EventPublisher eventPublisher) {
        this.medicationRepo = medicationRepo;
        this.prescriptionRepo = prescriptionRepo;
        this.eventPublisher = eventPublisher;
    }

    public Medication addOrRestockMedication(Medication med) {
        if (med == null) {
            throw new InvalidOperationException("Medication cannot be null.");
        }
        if (med.getName() == null || med.getName().isBlank()) {
            throw new InvalidOperationException("Medication name cannot be empty.");
        }
        if (med.getId() == null || med.getId().isBlank()) {
            throw new InvalidOperationException("Medication ID cannot be empty.");
        }
        if (med.getStockQuantity() <= 0) {
            throw new InvalidOperationException(med.getName()+ " stock quantity must be greater than 0.");
        }
        if (Double.isNaN(med.getUnitPrice()) || med.getUnitPrice() < 0) {
            throw new InvalidOperationException(med.getName()+ " unit price cannot be less than 0.");
        }
        if (med.getReorderLevel() <= 0) {
            throw new InvalidOperationException(med.getName() + " reorder level must be greater than 0.");
        }
        Optional<Medication> existing = medicationRepo.findById(med.getId());

        if (existing.isEmpty()) {
            medicationRepo.save(med);
            return med;
        }

        Medication current = existing.get();
        current.setStockQuantity(current.getStockQuantity() + med.getStockQuantity());
        medicationRepo.save(current);
        return current;
    }

    public double dispensePrescription(String prescriptionId, boolean allowPartial) {
        // TODO: افحص المخزون لكل دواء؛ لو ناقص ومش مسموح بالصرف الجزئي ارمي InsufficientStockException،
        // استخدم DispenseMedicationCommand للخصم، ولو وصل لـ reorderLevel انشر LOW_STOCK_ALERT، ورجع تكلفة الأدوية المصروفة[cite: 7, 11]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public List<Prescription> getPendingPrescriptions() { /* TODO */ return null; }
    public List<Medication> getLowStockMedications() { /* TODO */ return null; }
    public List<Medication> getAllMedications() { return medicationRepo.findAll(); }
}
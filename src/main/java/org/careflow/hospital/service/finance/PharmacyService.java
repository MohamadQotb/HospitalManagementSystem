package org.careflow.hospital.service.finance;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionStatus;
import org.careflow.hospital.exception.InsufficientStockException;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.service.finance.command.DispenseMedicationCommand;
import java.util.ArrayList;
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
        if (prescriptionId == null || prescriptionId.isBlank()) {
            throw new InvalidOperationException("Prescription ID cannot be empty.");
        }
        Optional<Prescription> found = prescriptionRepo.findById(prescriptionId);
        if (found.isEmpty()) {
            throw new InvalidOperationException("Prescription not found: " + prescriptionId);
        }
        Prescription prescription = found.get();

        if (prescription.getStatus() == PrescriptionStatus.DISPENSED
                || prescription.getStatus() == PrescriptionStatus.REJECTED) {
            throw new InvalidOperationException(
                    "Prescription " + prescriptionId + " is already " + prescription.getStatus() + ".");
        }
        List<DispenseMedicationCommand> commands = new ArrayList<>();
        for (PrescriptionItem item : prescription.getItems()) {
            int owed = item.getQuantityRequested() - item.getQuantityDispensed();
            if (owed <= 0) {
                continue;
            }
            Optional<Medication> medFound = medicationRepo.findById(item.getMedicationId());
            if (medFound.isEmpty()) {
                throw new InvalidOperationException("Medication not found: " + item.getMedicationName());
            }
            Medication med = medFound.get();
            int quantity = owed;
            if (med.getStockQuantity() < owed) {
                if (!allowPartial) {
                    throw new InsufficientStockException("Not enough stock for " + med.getName()
                            + " (needed " + owed + ", available " + med.getStockQuantity() + ").");
                }
                quantity = med.getStockQuantity();
            }
            if (quantity <= 0) {
                continue;
            }
            commands.add(new DispenseMedicationCommand(med, item, quantity));
        }
        if (commands.isEmpty()) {
            throw new InsufficientStockException("None of the prescribed medications are in stock.");
        }
        List<DispenseMedicationCommand> executed = new ArrayList<>();
        try {
            for (DispenseMedicationCommand command : commands) {
                command.execute();
                executed.add(command);
            }
        } catch (RuntimeException e) {
            undoAll(executed);
            throw e;
        }
        PrescriptionStatus originalStatus = prescription.getStatus();
        double totalCost = 0.0;
        try {
            for (DispenseMedicationCommand command : commands) {
                Medication med = command.getMedication();
                totalCost += command.getQuantityToDispense() * med.getUnitPrice();
                medicationRepo.save(med);
            }
            boolean fullyDispensed = true;
            for (PrescriptionItem item : prescription.getItems()) {
                if (item.getQuantityDispensed() < item.getQuantityRequested()) {
                    fullyDispensed = false;
                    break;
                }
            }
            prescription.setStatus(fullyDispensed ? PrescriptionStatus.DISPENSED : PrescriptionStatus.PARTIALLY_DISPENSED);
            prescriptionRepo.save(prescription);
        } catch (RuntimeException e) {
            undoAll(executed);
            prescription.setStatus(originalStatus);
            resaveMedications(commands);
            throw e;
        }
        boolean done = prescription.getStatus() == PrescriptionStatus.DISPENSED;
        eventPublisher.publish(new HospitalEvent(EventType.PRESCRIPTION_DISPENSED, "Prescription " + prescriptionId + (done ? " dispensed." : " partially dispensed."), prescriptionId));
        for (DispenseMedicationCommand command : commands) {
            Medication med = command.getMedication();
            if (med.isOutOfStock()) {
                eventPublisher.publish(new HospitalEvent(
                        EventType.LOW_STOCK_ALERT,
                        med.getName() + " is out of stock.",
                        med.getId()));
            } else if (med.isLowStock()) {
                eventPublisher.publish(new HospitalEvent(
                        EventType.LOW_STOCK_ALERT,
                        med.getName() + " is low on stock (" + med.getStockQuantity() + " left).",
                        med.getId()));
            }
        }
        return totalCost;
    }

    private void resaveMedications(List<DispenseMedicationCommand> commands) {
        for (DispenseMedicationCommand command : commands) {
            try {
                medicationRepo.save(command.getMedication());
            } catch (RuntimeException ignored) {

            }
        }
    }

    private void undoAll(List<DispenseMedicationCommand> executed) {
        for (int i = executed.size() - 1; i >= 0; i--) {
            executed.get(i).undo();
        }
    }

    public List<Prescription> getPendingPrescriptions() {
        List<Prescription> pending = new ArrayList<>();
        for (Prescription p : prescriptionRepo.findAll()) {
            if (p.getStatus() == PrescriptionStatus.PENDING || p.getStatus() == PrescriptionStatus.PARTIALLY_DISPENSED) {
                pending.add(p);
            }
        }
        return pending;
    }

    public List<Medication> getLowStockMedications() {
        List<Medication> lowStock = new ArrayList<>();
        for (Medication m : medicationRepo.findAll()) {
            if (m.isLowStock() || m.isOutOfStock()) {
                lowStock.add(m);
            }
        }
        return lowStock;
    }

    public List<Medication> getAllMedications() { return medicationRepo.findAll(); }
}
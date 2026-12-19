package org.careflow.hospital.service.finance;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.InvoiceItem;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionStatus;
import org.careflow.hospital.exception.InsufficientStockException;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.service.finance.command.DispenseMedicationCommand;
import org.careflow.hospital.util.IdGenerator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Objects;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.repository.DataRepository;
import java.util.List;
import java.util.Optional;

public class PharmacyService {
    private static final String MEDICATION_ID_PREFIX = "MED";

    private final DataRepository<Medication> medicationRepo;
    private final DataRepository<Prescription> prescriptionRepo;
    private final EventPublisher eventPublisher;

    public PharmacyService(DataRepository<Medication> medicationRepo, DataRepository<Prescription> prescriptionRepo, EventPublisher eventPublisher) {
        this.medicationRepo = Objects.requireNonNull(medicationRepo, "medicationRepo must not be null");
        this.prescriptionRepo = Objects.requireNonNull(prescriptionRepo, "prescriptionRepo must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
    }

    public static final class DispenseResult {
        private final Prescription prescription;
        private final PrescriptionStatus previousStatus;
        private final List<DispenseMedicationCommand> executedCommands;
        private final List<InvoiceItem> invoiceItems;
        private final double totalCost;

        public DispenseResult(Prescription prescription,
                              PrescriptionStatus previousStatus,
                              List<DispenseMedicationCommand> executedCommands,
                              List<InvoiceItem> invoiceItems,
                              double totalCost) {
            this.prescription = prescription;
            this.previousStatus = previousStatus;
            this.executedCommands = Collections.unmodifiableList(new ArrayList<>(executedCommands));
            this.invoiceItems = Collections.unmodifiableList(new ArrayList<>(invoiceItems));
            this.totalCost = totalCost;
        }

        public Prescription getPrescription() { return prescription; }
        public PrescriptionStatus getPreviousStatus() { return previousStatus; }
        public List<DispenseMedicationCommand> getExecutedCommands() { return executedCommands; }
        public List<InvoiceItem> getInvoiceItems() { return invoiceItems; }
        public double getTotalCost() { return totalCost; }
    }

    public Medication addOrRestockMedication(Medication med) {
        if (med == null) {
            throw new InvalidOperationException("Medication cannot be null.");
        }
        if (med.getName() == null || med.getName().isBlank()) {
            throw new InvalidOperationException("Medication name cannot be empty.");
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
        if (med.getId() == null || med.getId().isBlank()) {
            med.setId(IdGenerator.nextId(MEDICATION_ID_PREFIX, medicationRepo.findAll()));
            medicationRepo.save(med);
            return med;
        }
        med.setId(med.getId().trim());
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
        return dispensePrescriptionWithResult(prescriptionId, allowPartial).getTotalCost();
    }

    public DispenseResult dispensePrescriptionWithResult(String prescriptionId, boolean allowPartial) {
        if (prescriptionId == null || prescriptionId.isBlank()) {
            throw new InvalidOperationException("Prescription ID cannot be empty.");
        }
        Optional<Prescription> found = prescriptionRepo.findById(prescriptionId.trim());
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
        List<InvoiceItem> invoiceItems = new ArrayList<>();
        try {
            for (DispenseMedicationCommand command : commands) {
                Medication med = command.getMedication();
                int qty = command.getQuantityToDispense();
                totalCost += qty * med.getUnitPrice();
                invoiceItems.add(new InvoiceItem("Medication: " + med.getName(), qty, med.getUnitPrice()));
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
        eventPublisher.publish(new HospitalEvent(EventType.PRESCRIPTION_DISPENSED, "Prescription " + prescription.getId() + (done ? " dispensed." : " partially dispensed."), prescription.getId()));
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
        return new DispenseResult(prescription, originalStatus, executed, invoiceItems, totalCost);
    }

    public void undoDispense(DispenseResult result) {
        if (result == null) {
            return;
        }
        undoAll(result.getExecutedCommands());
        Prescription prescription = result.getPrescription();
        prescription.setStatus(result.getPreviousStatus());
        resaveMedications(result.getExecutedCommands());
        prescriptionRepo.save(prescription);
    }

    public Prescription rejectPrescription(String prescriptionId) {
        if (prescriptionId == null || prescriptionId.isBlank()) {
            throw new InvalidOperationException("Prescription ID cannot be empty.");
        }
        Prescription prescription = prescriptionRepo.findById(prescriptionId.trim())
                .orElseThrow(() -> new InvalidOperationException("Prescription not found: " + prescriptionId));
        if (prescription.getStatus() != PrescriptionStatus.PENDING) {
            throw new InvalidOperationException(
                    "Only a pending prescription can be rejected (current status: " + prescription.getStatus() + ").");
        }
        PrescriptionStatus previous = prescription.getStatus();
        prescription.setStatus(PrescriptionStatus.REJECTED);
        try {
            prescriptionRepo.save(prescription);
        } catch (RuntimeException e) {
            prescription.setStatus(previous);
            throw e;
        }
        return prescription;
    }

    public Medication getMedicationById(String medicationId) {
        if (medicationId == null || medicationId.isBlank()) {
            throw new InvalidOperationException("Medication ID cannot be empty.");
        }
        return medicationRepo.findById(medicationId.trim())
                .orElseThrow(() -> new InvalidOperationException("Medication not found: " + medicationId));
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
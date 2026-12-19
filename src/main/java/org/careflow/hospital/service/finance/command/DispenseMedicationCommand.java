package org.careflow.hospital.service.finance.command;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.exception.InsufficientStockException;

public class DispenseMedicationCommand implements HospitalCommand {
    private final Medication medication;
    private final PrescriptionItem item;
    private final int quantityToDispense;
    private boolean executed=false;

    public DispenseMedicationCommand(Medication medication,PrescriptionItem item,int quantityToDispense){
        if (medication == null) {
            throw new InvalidOperationException("Medication cannot be null.");
        }
        if (item == null) {
            throw new InvalidOperationException("Prescription item cannot be null.");
        }
        if (quantityToDispense <= 0) {
            throw new InvalidOperationException("Quantity must be greater than 0.");
        }
        this.quantityToDispense=quantityToDispense;
        this.medication=medication;
        this.item=item;
    }
    @Override
    public void execute() {
        if (executed) {
            throw new InvalidOperationException("Command has already been executed.");
        }
        if(quantityToDispense > medication.getStockQuantity()){
            throw new InsufficientStockException("Not enough stock for " + medication.getName() + ".");
        }
        if (quantityToDispense > item.getQuantityRequested()-item.getQuantityDispensed()) {
            throw new InvalidOperationException("Cannot dispense more than the quantity still owed.");
        }
        item.setQuantityDispensed(item.getQuantityDispensed()+quantityToDispense);
        medication.setStockQuantity(medication.getStockQuantity()-quantityToDispense);
        executed=true;
    }

    @Override
    public void undo() {
        if (!executed) {
            throw new InvalidOperationException("Command has not been executed yet.");
        }
        item.setQuantityDispensed(item.getQuantityDispensed()-quantityToDispense);
        medication.setStockQuantity(medication.getStockQuantity()+quantityToDispense);
        executed=false;
    }
    public Medication getMedication() {
        return medication;
    }

    public int getQuantityToDispense() {
        return quantityToDispense;
    }
}

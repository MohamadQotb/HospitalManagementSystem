package org.careflow.hospital.service.finance.decorator;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.InvoiceItem;
import org.careflow.hospital.model.Medication;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MedicationBillDecorator extends BillDecorator {
    private final List<InvoiceItem> medicationItems;

    public MedicationBillDecorator(Billable wrappedBill, Medication medication, int quantity) {
        this(
                wrappedBill,
                validateMedicationName(medication),
                quantity,
                medication.getUnitPrice()
        );
    }

    public MedicationBillDecorator(Billable wrappedBill, String medicationName, int quantity, double unitPrice) {
        super(wrappedBill);
        if (medicationName == null || medicationName.isBlank()) {
            throw new InvalidOperationException("Medication name cannot be empty.");
        }
        if (quantity <= 0) {
            throw new InvalidOperationException("Medication quantity must be greater than zero.");
        }
        if (Double.isNaN(unitPrice) || unitPrice < 0) {
            throw new InvalidOperationException("Medication unit price cannot be negative.");
        }
        this.medicationItems = List.of(new InvoiceItem("Medication: " + medicationName, quantity, unitPrice));
    }

    public MedicationBillDecorator(Billable wrappedBill, List<InvoiceItem> medicationItems) {
        super(wrappedBill);
        if (medicationItems == null) {
            throw new InvalidOperationException("Medication items list cannot be null.");
        }
        List<InvoiceItem> validated = new ArrayList<>();
        for (InvoiceItem item : medicationItems) {
            if (item == null) {
                throw new InvalidOperationException("Medication item cannot be null.");
            }
            if (item.getDescription() == null || item.getDescription().isBlank()) {
                throw new InvalidOperationException("Medication item description cannot be empty.");
            }
            if (item.getQuantity() <= 0) {
                throw new InvalidOperationException("Medication quantity must be greater than zero.");
            }
            if (Double.isNaN(item.getUnitPrice()) || item.getUnitPrice() < 0) {
                throw new InvalidOperationException("Medication unit price cannot be negative.");
            }
            validated.add(new InvoiceItem(item.getDescription(), item.getQuantity(), item.getUnitPrice()));
        }
        this.medicationItems = Collections.unmodifiableList(validated);
    }

    private static String validateMedicationName(Medication medication) {
        if (medication == null) {
            throw new InvalidOperationException("Medication cannot be null.");
        }
        return medication.getName();
    }

    @Override
    public double calculateTotal() {
        double medicationTotal = medicationItems.stream()
                .mapToDouble(InvoiceItem::getAmount)
                .sum();
        return super.calculateTotal() + medicationTotal;
    }

    @Override
    public List<InvoiceItem> getItems() {
        List<InvoiceItem> items = super.getItems();
        items.addAll(medicationItems);
        return items;
    }
}

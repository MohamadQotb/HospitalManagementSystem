package org.careflow.hospital.service.finance.decorator;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.InvoiceItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class LabTestBillDecorator extends BillDecorator {
    private final List<InvoiceItem> labTestItems;

    public LabTestBillDecorator(Billable wrappedBill, String testName, double price) {
        this(wrappedBill, testName, 1, price);
    }

    public LabTestBillDecorator(Billable wrappedBill, String testName, int quantity, double unitPrice) {
        super(wrappedBill);
        if (testName == null || testName.isBlank()) {
            throw new InvalidOperationException("Lab test name cannot be empty.");
        }
        if (quantity <= 0) {
            throw new InvalidOperationException("Lab test quantity must be greater than zero.");
        }
        if (Double.isNaN(unitPrice) || unitPrice < 0) {
            throw new InvalidOperationException("Lab test price cannot be negative.");
        }
        this.labTestItems = List.of(new InvoiceItem("Lab Test: " + testName, quantity, unitPrice));
    }

    public LabTestBillDecorator(Billable wrappedBill, List<InvoiceItem> labTestItems) {
        super(wrappedBill);
        if (labTestItems == null) {
            throw new InvalidOperationException("Lab test items list cannot be null.");
        }
        List<InvoiceItem> validated = new ArrayList<>();
        for (InvoiceItem item : labTestItems) {
            if (item == null) {
                throw new InvalidOperationException("Lab test item cannot be null.");
            }
            if (item.getDescription() == null || item.getDescription().isBlank()) {
                throw new InvalidOperationException("Lab test item description cannot be empty.");
            }
            if (item.getQuantity() <= 0) {
                throw new InvalidOperationException("Lab test quantity must be greater than zero.");
            }
            if (Double.isNaN(item.getUnitPrice()) || item.getUnitPrice() < 0) {
                throw new InvalidOperationException("Lab test price cannot be negative.");
            }
            validated.add(new InvoiceItem(item.getDescription(), item.getQuantity(), item.getUnitPrice()));
        }
        this.labTestItems = Collections.unmodifiableList(validated);
    }

    @Override
    public double calculateTotal() {
        double labTestsTotal = labTestItems.stream()
                .mapToDouble(InvoiceItem::getAmount)
                .sum();
        return super.calculateTotal() + labTestsTotal;
    }

    @Override
    public List<InvoiceItem> getItems() {
        List<InvoiceItem> items = super.getItems();
        items.addAll(labTestItems);
        return items;
    }
}

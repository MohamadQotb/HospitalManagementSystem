package org.careflow.hospital.service.finance.decorator;

import org.careflow.hospital.model.InvoiceItem;

import java.util.ArrayList;
import java.util.List;

/**
 * A bill with no items. It is the starting point for extra charges (medication, lab tests)
 * that are added to an invoice that already exists, so they don't carry a second consultation fee.
 */
public class EmptyBill implements Billable {
    @Override
    public double calculateTotal() {
        return 0.0;
    }

    @Override
    public List<InvoiceItem> getItems() {
        return new ArrayList<>();
    }
}
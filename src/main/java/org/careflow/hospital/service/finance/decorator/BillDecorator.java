package org.careflow.hospital.service.finance.decorator;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.InvoiceItem;

import java.util.ArrayList;
import java.util.List;

public abstract class BillDecorator implements Billable {
    protected final Billable wrappedBill;

    protected BillDecorator(Billable wrappedBill) {
        if (wrappedBill == null) {
            throw new InvalidOperationException("Wrapped bill cannot be null.");
        }
        this.wrappedBill = wrappedBill;
    }

    @Override
    public double calculateTotal() {
        return wrappedBill.calculateTotal();
    }

    @Override
    public List<InvoiceItem> getItems() {
        return new ArrayList<>(wrappedBill.getItems());
    }

    public Billable getWrappedBill() {
        return wrappedBill;
    }
}

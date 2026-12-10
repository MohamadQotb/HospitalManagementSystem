package org.careflow.hospital.service.finance.decorator;

import org.careflow.hospital.model.InvoiceItem;
import java.util.List;

public interface Billable {
    double calculateTotal();
    List<InvoiceItem> getItems();
}
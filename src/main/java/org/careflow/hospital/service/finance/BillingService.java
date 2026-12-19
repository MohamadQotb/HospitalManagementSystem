package org.careflow.hospital.service.finance;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.InvoiceItem;
import org.careflow.hospital.model.InvoiceStatus;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.service.finance.command.RecordPaymentCommand;
import org.careflow.hospital.service.finance.decorator.BaseConsultationBill;
import org.careflow.hospital.service.finance.decorator.Billable;
import org.careflow.hospital.service.finance.decorator.DiscountDecorator;
import org.careflow.hospital.util.IdGenerator;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class BillingService {
    private static final String INVOICE_ID_PREFIX = "INV";
    private static final double TOLERANCE = 0.005; // half a cent: avoids double rounding problems

    private final DataRepository<Invoice> invoiceRepo;
    private final EventPublisher eventPublisher;

    public BillingService(DataRepository<Invoice> invoiceRepo, EventPublisher eventPublisher) {
        this.invoiceRepo = Objects.requireNonNull(invoiceRepo, "invoiceRepo must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
    }

    public Invoice generateInvoice(String patientId, String consultationId, Billable billableDetails) {
        requireText(patientId, "Patient ID is required.");
        requireText(consultationId, "Consultation ID is required.");
        if (billableDetails == null) {
            throw new InvalidOperationException("Billable details are required.");
        }
        String normalizedPatientId = patientId.trim();
        String normalizedConsultationId = consultationId.trim();

        List<Invoice> existing = invoiceRepo.findAll();
        for (Invoice invoice : existing) {
            if (normalizedConsultationId.equals(invoice.getConsultationId())) {
                throw new InvalidOperationException(
                        "An invoice already exists for consultation " + normalizedConsultationId + ".");
            }
        }

        List<InvoiceItem> items = new ArrayList<>(billableDetails.getItems());
        if (items.isEmpty()) {
            throw new InvalidOperationException("An invoice must have at least one item.");
        }
        double discount = discountOf(items, billableDetails.calculateTotal());

        String id = IdGenerator.nextId(INVOICE_ID_PREFIX, existing);
        Invoice invoice = new Invoice(id, normalizedPatientId, normalizedConsultationId, items, discount);
        if (invoice.getTotal() < TOLERANCE) {
            invoice.setStatus(InvoiceStatus.PAID); // nothing to pay
        }
        invoiceRepo.save(invoice);
        return invoice;
    }

    public Invoice addChargesToInvoice(String invoiceId, Billable extraCharges) {
        if (extraCharges == null) {
            throw new InvalidOperationException("Extra charges are required.");
        }
        Invoice invoice = getInvoiceById(invoiceId);
        List<InvoiceItem> extraItems = extraCharges.getItems();
        if (extraItems.isEmpty()) {
            throw new InvalidOperationException("There are no charges to add.");
        }

        List<InvoiceItem> previousItems = invoice.getItems();
        double previousDiscount = invoice.getDiscount();
        InvoiceStatus previousStatus = invoice.getStatus();

        List<InvoiceItem> updatedItems = previousItems == null ? new ArrayList<>() : new ArrayList<>(previousItems);
        updatedItems.addAll(extraItems);
        invoice.setItems(updatedItems);
        invoice.setDiscount(previousDiscount + discountOf(extraItems, extraCharges.calculateTotal()));
        invoice.setStatus(statusFor(invoice));
        try {
            invoiceRepo.save(invoice);
        } catch (RuntimeException e) {
            invoice.setItems(previousItems);
            invoice.setDiscount(previousDiscount);
            invoice.setStatus(previousStatus);
            throw e;
        }
        return invoice;
    }

    public Invoice processPayment(String invoiceId, double amount, String method) {
        Invoice invoice = getInvoiceById(invoiceId);
        int paymentCount = invoice.getPayments() == null ? 0 : invoice.getPayments().size();
        String paymentId = invoice.getId() + "-PAY-" + (paymentCount + 1);

        RecordPaymentCommand command = new RecordPaymentCommand(invoice, paymentId, amount, method);
        command.execute();
        try {
            invoiceRepo.save(invoice);
        } catch (RuntimeException e) {
            command.undo();
            throw e;
        }
        eventPublisher.publish(new HospitalEvent(EventType.PAYMENT_RECEIVED,
                "Payment of " + amount + " received for invoice " + invoice.getId() + ".", invoice.getId()));
        return invoice;
    }

    public Invoice getInvoiceById(String invoiceId) {
        requireText(invoiceId, "Invoice ID is required.");
        return invoiceRepo.findById(invoiceId.trim())
                .orElseThrow(() -> new InvalidOperationException("Invoice not found: " + invoiceId));
    }

    public Optional<Invoice> getInvoiceByConsultationId(String consultationId) {
        requireText(consultationId, "Consultation ID is required.");
        String normalizedId = consultationId.trim();
        return invoiceRepo.findAll().stream()
                .filter(invoice -> normalizedId.equals(invoice.getConsultationId()))
                .findFirst();
    }

    public Invoice applyDiscount(String invoiceId,
                                 double discountValue,
                                 DiscountDecorator.DiscountType discountType,
                                 String reason) {
        Invoice invoice = getInvoiceById(invoiceId);
        if (invoice.getStatus() == InvoiceStatus.PAID || invoice.getRemainingBalance() < TOLERANCE) {
            throw new InvalidOperationException("Cannot apply a discount to an already paid invoice.");
        }

        Billable currentNetBill = new BaseConsultationBill("Current Net Invoice Total", invoice.getTotal());
        DiscountDecorator decorated = new DiscountDecorator(currentNetBill, discountValue, discountType, reason);
        double additionalDiscount = Math.round(decorated.getDiscountAmount() * 100.0) / 100.0;
        if (additionalDiscount <= 0.0) {
            throw new InvalidOperationException("Discount amount must be greater than zero.");
        }

        double previousDiscount = invoice.getDiscount();
        InvoiceStatus previousStatus = invoice.getStatus();
        double newDiscount = Math.round((previousDiscount + additionalDiscount) * 100.0) / 100.0;
        double newTotal = Math.max(0.0, invoice.getSubtotal() - newDiscount);
        if (newTotal + TOLERANCE < invoice.getPaidAmount()) {
            throw new InvalidOperationException(
                    "Discount cannot reduce invoice total below the amount already paid.");
        }

        invoice.setDiscount(newDiscount);
        invoice.setStatus(statusFor(invoice));
        try {
            invoiceRepo.save(invoice);
        } catch (RuntimeException e) {
            invoice.setDiscount(previousDiscount);
            invoice.setStatus(previousStatus);
            throw e;
        }
        return invoice;
    }

    public List<Invoice> getPatientInvoices(String patientId) {
        requireText(patientId, "Patient ID is required.");
        String normalizedPatientId = patientId.trim();
        List<Invoice> result = new ArrayList<>();
        for (Invoice invoice : invoiceRepo.findAll()) {
            if (normalizedPatientId.equals(invoice.getPatientId())) {
                result.add(invoice);
            }
        }
        result.sort(Comparator.comparing(Invoice::getCreatedAt,
                Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())));
        return result;
    }

    public List<Invoice> getAllInvoices() {
        return invoiceRepo.findAll();
    }

    // The discount is the gap between the items' sum and what the decorator chain says the total is.
    private double discountOf(List<InvoiceItem> items, double chainTotal) {
        double itemsTotal = 0.0;
        for (InvoiceItem item : items) {
            itemsTotal += item.getAmount();
        }
        double discount = Math.round((itemsTotal - chainTotal) * 100.0) / 100.0;
        return Math.max(0.0, discount);
    }

    private InvoiceStatus statusFor(Invoice invoice) {
        if (invoice.getRemainingBalance() < TOLERANCE) {
            return InvoiceStatus.PAID;
        }
        if (invoice.getPaidAmount() > 0) {
            return InvoiceStatus.PARTIALLY_PAID;
        }
        return InvoiceStatus.UNPAID;
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new InvalidOperationException(message);
        }
    }
}
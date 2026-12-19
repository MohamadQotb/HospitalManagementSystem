package org.careflow.hospital.service.finance.command;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.InvoiceStatus;
import org.careflow.hospital.model.Payment;

import java.util.ArrayList;

public class RecordPaymentCommand implements HospitalCommand {
    private static final double TOLERANCE = 0.005; // half a cent: avoids double rounding problems

    private final Invoice invoice;
    private final String paymentId;
    private final double amount;
    private final String method;

    private boolean executed = false;
    private Payment payment;                 // the payment created by execute(), so undo() can remove it
    private double previousPaidAmount;       // saved by execute(), restored by undo()
    private InvoiceStatus previousStatus;    // saved by execute(), restored by undo()

    public RecordPaymentCommand(Invoice invoice, String paymentId, double amount, String method) {
        if (invoice == null) {
            throw new InvalidOperationException("Invoice cannot be null.");
        }
        if (paymentId == null || paymentId.isBlank()) {
            throw new InvalidOperationException("Payment ID cannot be empty.");
        }
        if (Double.isNaN(amount) || amount <= 0) {
            throw new InvalidOperationException("Payment amount must be greater than 0.");
        }
        if (method == null || method.isBlank()) {
            throw new InvalidOperationException("Payment method cannot be empty.");
        }
        this.invoice = invoice;
        this.paymentId = paymentId;
        this.amount = amount;
        this.method = method;
    }

    @Override
    public void execute() {
        if (executed) {
            throw new InvalidOperationException("Command has already been executed.");
        }
        double remaining = invoice.getRemainingBalance();
        if (remaining < TOLERANCE) {
            throw new InvalidOperationException("Invoice " + invoice.getId() + " is already fully paid.");
        }
        if (amount > remaining + TOLERANCE) {
            throw new InvalidOperationException("Payment of " + amount
                    + " exceeds the remaining balance of " + remaining + ".");
        }
        if (invoice.getPayments() == null) {
            invoice.setPayments(new ArrayList<>());
        }

        previousPaidAmount = invoice.getPaidAmount();
        previousStatus = invoice.getStatus();

        payment = new Payment(paymentId, amount, method);
        invoice.getPayments().add(payment);
        invoice.setPaidAmount(previousPaidAmount + amount);
        invoice.setStatus(invoice.getRemainingBalance() < TOLERANCE
                ? InvoiceStatus.PAID
                : InvoiceStatus.PARTIALLY_PAID);
        executed = true;
    }

    @Override
    public void undo() {
        if (!executed) {
            throw new InvalidOperationException("Command has not been executed yet.");
        }
        invoice.getPayments().remove(payment);
        invoice.setPaidAmount(previousPaidAmount);
        invoice.setStatus(previousStatus);
        executed = false;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public Payment getPayment() {
        return payment;
    }
}
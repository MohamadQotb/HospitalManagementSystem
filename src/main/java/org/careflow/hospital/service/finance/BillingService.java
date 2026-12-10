package org.careflow.hospital.service.finance;

import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.service.finance.decorator.Billable;
import java.util.List;

public class BillingService {
    private final DataRepository<Invoice> invoiceRepo;
    private final EventPublisher eventPublisher;

    public BillingService(DataRepository<Invoice> invoiceRepo, EventPublisher eventPublisher) {
        this.invoiceRepo = invoiceRepo;
        this.eventPublisher = eventPublisher;
    }

    public Invoice generateInvoice(String patientId, String consultationId, Billable billableDetails, double discount) {
        // TODO: ابني الفاتورة من billableDetails.getItems() واحفظها بحالة UNPAID[cite: 8]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public void addChargesToInvoice(String invoiceId, Billable extraCharges) { /* TODO: أضف تكلفة الأدوية أو التحاليل للفاتورة */ }

    public Invoice processPayment(String invoiceId, double amount, String method) {
        // TODO: ارفض المبالغ <= 0 أو الأكبر من المتبقي (InvalidOperationException)،
        // حدث الحالة لـ PARTIALLY_PAID أو PAID وانشر PAYMENT_RECEIVED[cite: 8, 11]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public List<Invoice> getPatientInvoices(String patientId) { /* TODO */ return null; }
    public List<Invoice> getAllInvoices() { return invoiceRepo.findAll(); }
}
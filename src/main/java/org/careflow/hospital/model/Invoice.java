// Invoice.java
package org.careflow.hospital.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Invoice implements Identifiable {
    private String id;
    private String patientId;
    private String consultationId;
    private LocalDateTime createdAt;
    private List<InvoiceItem> items = new ArrayList<>();
    private double discount;
    private double paidAmount;
    private InvoiceStatus status;
    private List<Payment> payments = new ArrayList<>();

    public Invoice() {}

    public Invoice(String id, String patientId, String consultationId, List<InvoiceItem> items, double discount) {
        this.id = id;
        this.patientId = patientId;
        this.consultationId = consultationId;
        this.createdAt = LocalDateTime.now();
        this.items = items;
        this.discount = discount;
        this.paidAmount = 0.0;
        this.status = InvoiceStatus.UNPAID;
    }

    public double getSubtotal() {
        return items.stream().mapToDouble(InvoiceItem::getAmount).sum();
    }

    public double getTotal() {
        return Math.max(0.0, getSubtotal() - discount);
    }

    public double getRemainingBalance() {
        return Math.max(0.0, getTotal() - paidAmount);
    }

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPatientId() { return patientId; }
    public void setPatientId(String patientId) { this.patientId = patientId; }
    public String getConsultationId() { return consultationId; }
    public void setConsultationId(String consultationId) { this.consultationId = consultationId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public List<InvoiceItem> getItems() { return items; }
    public void setItems(List<InvoiceItem> items) { this.items = items; }
    public double getDiscount() { return discount; }
    public void setDiscount(double discount) { this.discount = discount; }
    public double getPaidAmount() { return paidAmount; }
    public void setPaidAmount(double paidAmount) { this.paidAmount = paidAmount; }
    public InvoiceStatus getStatus() { return status; }
    public void setStatus(InvoiceStatus status) { this.status = status; }
    public List<Payment> getPayments() { return payments; }
    public void setPayments(List<Payment> payments) { this.payments = payments; }
}
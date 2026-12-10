// InvoiceItem.java
package org.careflow.hospital.model;

public class InvoiceItem {
    private String description;
    private int quantity;
    private double unitPrice;

    public InvoiceItem() {}

    public InvoiceItem(String description, int quantity, double unitPrice) {
        this.description = description;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public double getAmount() { return quantity * unitPrice; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public double getUnitPrice() { return unitPrice; }
    public void setUnitPrice(double unitPrice) { this.unitPrice = unitPrice; }
}
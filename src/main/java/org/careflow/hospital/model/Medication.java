// Medication.java
package org.careflow.hospital.model;

public class Medication implements Identifiable {
    private String id;
    private String name;
    private String category;
    private int stockQuantity;
    private int reorderLevel;
    private double unitPrice;

    public Medication() {}

    public Medication(String id, String name, String category, int stockQuantity, int reorderLevel, double unitPrice) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.stockQuantity = stockQuantity;
        this.reorderLevel = reorderLevel;
        this.unitPrice = unitPrice;
    }

    public boolean isLowStock() { return stockQuantity > 0 && stockQuantity <= reorderLevel; }
    public boolean isOutOfStock() { return stockQuantity <= 0; }

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public int getStockQuantity() { return stockQuantity; }
    public void setStockQuantity(int stockQuantity) { this.stockQuantity = stockQuantity; }
    public int getReorderLevel() { return reorderLevel; }
    public void setReorderLevel(int reorderLevel) { this.reorderLevel = reorderLevel; }
    public double getUnitPrice() { return unitPrice; }
    public void setUnitPrice(double unitPrice) { this.unitPrice = unitPrice; }
}
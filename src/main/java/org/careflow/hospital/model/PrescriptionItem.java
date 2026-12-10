// PrescriptionItem.java
package org.careflow.hospital.model;

public class PrescriptionItem {
    private String medicationId;
    private String medicationName;
    private String dosage;
    private String frequency;
    private int durationDays;
    private int quantityRequested;
    private int quantityDispensed;
    private String instructions;

    public PrescriptionItem() {}

    public PrescriptionItem(String medicationId, String medicationName, String dosage,
                            String frequency, int durationDays, int quantityRequested, String instructions) {
        this.medicationId = medicationId;
        this.medicationName = medicationName;
        this.dosage = dosage;
        this.frequency = frequency;
        this.durationDays = durationDays;
        this.quantityRequested = quantityRequested;
        this.quantityDispensed = 0;
        this.instructions = instructions;
    }

    public String getMedicationId() { return medicationId; }
    public void setMedicationId(String medicationId) { this.medicationId = medicationId; }
    public String getMedicationName() { return medicationName; }
    public void setMedicationName(String medicationName) { this.medicationName = medicationName; }
    public String getDosage() { return dosage; }
    public void setDosage(String dosage) { this.dosage = dosage; }
    public String getFrequency() { return frequency; }
    public void setFrequency(String frequency) { this.frequency = frequency; }
    public int getDurationDays() { return durationDays; }
    public void setDurationDays(int durationDays) { this.durationDays = durationDays; }
    public int getQuantityRequested() { return quantityRequested; }
    public void setQuantityRequested(int quantityRequested) { this.quantityRequested = quantityRequested; }
    public int getQuantityDispensed() { return quantityDispensed; }
    public void setQuantityDispensed(int quantityDispensed) { this.quantityDispensed = quantityDispensed; }
    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }
}
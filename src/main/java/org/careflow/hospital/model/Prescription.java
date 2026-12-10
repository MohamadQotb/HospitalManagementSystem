// Prescription.java
package org.careflow.hospital.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Prescription implements Identifiable {
    private String id;
    private String consultationId;
    private String patientId;
    private String doctorId;
    private LocalDateTime issuedAt;
    private PrescriptionStatus status;
    private List<PrescriptionItem> items = new ArrayList<>();

    public Prescription() {}

    public Prescription(String id, String consultationId, String patientId, String doctorId, List<PrescriptionItem> items) {
        this.id = id;
        this.consultationId = consultationId;
        this.patientId = patientId;
        this.doctorId = doctorId;
        this.issuedAt = LocalDateTime.now();
        this.status = PrescriptionStatus.PENDING;
        this.items = items;
    }

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getConsultationId() { return consultationId; }
    public void setConsultationId(String consultationId) { this.consultationId = consultationId; }
    public String getPatientId() { return patientId; }
    public void setPatientId(String patientId) { this.patientId = patientId; }
    public String getDoctorId() { return doctorId; }
    public void setDoctorId(String doctorId) { this.doctorId = doctorId; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
    public void setIssuedAt(LocalDateTime issuedAt) { this.issuedAt = issuedAt; }
    public PrescriptionStatus getStatus() { return status; }
    public void setStatus(PrescriptionStatus status) { this.status = status; }
    public List<PrescriptionItem> getItems() { return items; }
    public void setItems(List<PrescriptionItem> items) { this.items = items; }
}
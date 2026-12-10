// Consultation.java
package org.careflow.hospital.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Consultation implements Identifiable {
    private String id;
    private String appointmentId;
    private String patientId;
    private String doctorId;
    private LocalDateTime consultationDate;
    private String symptoms;
    private VitalSigns vitalSigns;
    private String diagnosis;
    private String clinicalNotes;
    private List<String> requestedTests = new ArrayList<>();
    private String prescriptionId;

    public Consultation() {}

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getAppointmentId() { return appointmentId; }
    public void setAppointmentId(String appointmentId) { this.appointmentId = appointmentId; }
    public String getPatientId() { return patientId; }
    public void setPatientId(String patientId) { this.patientId = patientId; }
    public String getDoctorId() { return doctorId; }
    public void setDoctorId(String doctorId) { this.doctorId = doctorId; }
    public LocalDateTime getConsultationDate() { return consultationDate; }
    public void setConsultationDate(LocalDateTime consultationDate) { this.consultationDate = consultationDate; }
    public String getSymptoms() { return symptoms; }
    public void setSymptoms(String symptoms) { this.symptoms = symptoms; }
    public VitalSigns getVitalSigns() { return vitalSigns; }
    public void setVitalSigns(VitalSigns vitalSigns) { this.vitalSigns = vitalSigns; }
    public String getDiagnosis() { return diagnosis; }
    public void setDiagnosis(String diagnosis) { this.diagnosis = diagnosis; }
    public String getClinicalNotes() { return clinicalNotes; }
    public void setClinicalNotes(String clinicalNotes) { this.clinicalNotes = clinicalNotes; }
    public List<String> getRequestedTests() { return requestedTests; }
    public void setRequestedTests(List<String> requestedTests) { this.requestedTests = requestedTests; }
    public String getPrescriptionId() { return prescriptionId; }
    public void setPrescriptionId(String prescriptionId) { this.prescriptionId = prescriptionId; }
}
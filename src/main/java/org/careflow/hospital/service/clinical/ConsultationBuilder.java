package org.careflow.hospital.service.clinical;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.VitalSigns;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ConsultationBuilder {
    private final Consultation consultation = new Consultation();

    public ConsultationBuilder(String id, String appointmentId, String patientId, String doctorId) {
        consultation.setId(id);
        consultation.setAppointmentId(appointmentId);
        consultation.setPatientId(patientId);
        consultation.setDoctorId(doctorId);
        consultation.setConsultationDate(LocalDateTime.now());
    }

    public ConsultationBuilder withSymptoms(String symptoms) { consultation.setSymptoms(symptoms); return this; }
    public ConsultationBuilder withVitalSigns(VitalSigns vitals) { consultation.setVitalSigns(vitals); return this; }
    public ConsultationBuilder withDiagnosis(String diagnosis) { consultation.setDiagnosis(diagnosis); return this; }
    public ConsultationBuilder withNotes(String notes) { consultation.setClinicalNotes(notes); return this; }
    public ConsultationBuilder withRequestedTests(List<String> tests) { consultation.setRequestedTests(new ArrayList<>(tests)); return this; }
    public ConsultationBuilder withPrescriptionId(String prescriptionId) { consultation.setPrescriptionId(prescriptionId); return this; }

    public Consultation build() {
        if (consultation.getPatientId() == null || consultation.getDoctorId() == null) {
            throw new InvalidOperationException("Consultation must have a valid patient and doctor.");
        }
        if (consultation.getDiagnosis() == null || consultation.getDiagnosis().isBlank()) {
            throw new InvalidOperationException("Diagnosis is required before completing consultation.");
        }
        return consultation;
    }
}
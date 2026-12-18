package org.careflow.hospital.service.clinical;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.VitalSigns;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ConsultationBuilder {
    private final Consultation consultation = new Consultation();

    public ConsultationBuilder(String appointmentId, String patientId, String doctorId) {
        consultation.setAppointmentId(appointmentId != null ? appointmentId.trim() : null);
        consultation.setPatientId(patientId != null ? patientId.trim() : null);
        consultation.setDoctorId(doctorId != null ? doctorId.trim() : null);
        consultation.setConsultationDate(LocalDateTime.now());
    }

    public ConsultationBuilder withId(String id) {
        consultation.setId(id != null ? id.trim() : null);
        return this;
    }

    public ConsultationBuilder withSymptoms(String symptoms) {
        consultation.setSymptoms(symptoms != null ? symptoms.trim() : null);
        return this;
    }

    public ConsultationBuilder withVitalSigns(VitalSigns vitals) {
        consultation.setVitalSigns(vitals);
        return this;
    }

    public ConsultationBuilder withDiagnosis(String diagnosis) {
        consultation.setDiagnosis(diagnosis != null ? diagnosis.trim() : null);
        return this;
    }

    public ConsultationBuilder withNotes(String notes) {
        consultation.setClinicalNotes(notes != null ? notes.trim() : null);
        return this;
    }

    public ConsultationBuilder withRequestedTests(List<String> tests) {
        if (tests == null) {
            consultation.setRequestedTests(new ArrayList<>());
            return this;
        }

        List<String> cleaned = new ArrayList<>();
        for (String test : tests) {
            if (test == null || test.isBlank()) {
                throw new InvalidOperationException("Test name cannot be empty.");
            }
            cleaned.add(test.trim());
        }

        consultation.setRequestedTests(cleaned);
        return this;
    }

    public ConsultationBuilder withPrescriptionId(String prescriptionId) {
        consultation.setPrescriptionId(prescriptionId != null ? prescriptionId.trim() : null);
        return this;
    }

    public Consultation build() {
        if (consultation.getAppointmentId() == null || consultation.getAppointmentId().isBlank()) {
            throw new InvalidOperationException("Appointment ID is required.");
        }

        if (consultation.getPatientId() == null || consultation.getPatientId().isBlank()) {
            throw new InvalidOperationException("Patient ID is required.");
        }

        if (consultation.getDoctorId() == null || consultation.getDoctorId().isBlank()) {
            throw new InvalidOperationException("Doctor ID is required.");
        }

        if (consultation.getDiagnosis() == null || consultation.getDiagnosis().isBlank()) {
            throw new InvalidOperationException("Diagnosis is required.");
        }

        VitalSigns vitals = consultation.getVitalSigns();
        VitalSigns vitalsCopy = null;
        if (vitals != null) {
            if (vitals.getBloodPressure() == null || vitals.getBloodPressure().isBlank()) {
                throw new InvalidOperationException("Blood pressure is required.");
            }

            if (vitals.getHeartRate() <= 0 || vitals.getHeartRate() > 300) {
                throw new InvalidOperationException("Heart rate must be between 1 and 300.");
            }

            if (Double.isNaN(vitals.getTemperature()) || vitals.getTemperature() < 30.0 || vitals.getTemperature() > 45.0) {
                throw new InvalidOperationException("Temperature must be between 30.0 and 45.0.");
            }

            if (vitals.getOxygenSaturation() < 0 || vitals.getOxygenSaturation() > 100) {
                throw new InvalidOperationException("Oxygen saturation must be between 0 and 100.");
            }

            vitalsCopy = new VitalSigns(
                    vitals.getBloodPressure().trim(),
                    vitals.getHeartRate(),
                    vitals.getTemperature(),
                    vitals.getOxygenSaturation()
            );
        }

        Consultation built = new Consultation();
        built.setId(consultation.getId());
        built.setAppointmentId(consultation.getAppointmentId());
        built.setPatientId(consultation.getPatientId());
        built.setDoctorId(consultation.getDoctorId());
        built.setConsultationDate(consultation.getConsultationDate());
        built.setSymptoms(consultation.getSymptoms());
        built.setVitalSigns(vitalsCopy);
        built.setDiagnosis(consultation.getDiagnosis());
        built.setClinicalNotes(consultation.getClinicalNotes());
        built.setRequestedTests(new ArrayList<>(consultation.getRequestedTests()));
        built.setPrescriptionId(consultation.getPrescriptionId());
        return built;
    }
}

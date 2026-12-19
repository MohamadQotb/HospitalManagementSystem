package org.careflow.hospital.service.clinical;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.util.IdGenerator;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ClinicalService {
    private static final String CONSULTATION_ID_PREFIX = "CON";
    private static final String PRESCRIPTION_ID_PREFIX = "RX";

    private final DataRepository<Consultation> consultationRepo;
    private final DataRepository<Prescription> prescriptionRepo;
    private final EventPublisher eventPublisher;

    public ClinicalService(DataRepository<Consultation> consultationRepo,
                           DataRepository<Prescription> prescriptionRepo,
                           EventPublisher eventPublisher) {
        this.consultationRepo = Objects.requireNonNull(consultationRepo, "consultationRepo must not be null");
        this.prescriptionRepo = Objects.requireNonNull(prescriptionRepo, "prescriptionRepo must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
    }

    public Consultation saveConsultation(ConsultationBuilder builder) {
        if (builder == null) {
            throw new InvalidOperationException("Consultation builder is required.");
        }

        Consultation consultation = builder.build();
        String appointmentId = consultation.getAppointmentId();
        String customId = consultation.getId();

        for (Consultation existing : consultationRepo.findAll()) {
            if (appointmentId.equals(existing.getAppointmentId())) {
                throw new InvalidOperationException("This appointment already has a consultation.");
            }

            if (customId != null && !customId.isBlank() && customId.equals(existing.getId())) {
                throw new InvalidOperationException("Consultation ID already exists: " + customId);
            }
        }

        if (customId == null || customId.isBlank()) {
            String newId = IdGenerator.nextId(CONSULTATION_ID_PREFIX, consultationRepo.findAll());
            consultation.setId(newId);
        }

        consultationRepo.save(consultation);

        eventPublisher.publish(new HospitalEvent(
                EventType.CONSULTATION_COMPLETED,
                "Consultation completed for patient " + consultation.getPatientId() + ".",
                consultation.getId()
        ));

        return consultation;
    }

    public Prescription createPrescription(String consultationId, String patientId,
                                           String doctorId, List<PrescriptionItem> items) {
        requireText(consultationId, "Consultation ID is required.");
        requireText(patientId, "Patient ID is required.");
        requireText(doctorId, "Doctor ID is required.");

        if (items == null || items.isEmpty()) {
            throw new InvalidOperationException("Prescription must have at least one medication.");
        }

        Consultation consultation = getConsultationById(consultationId.trim());

        if (consultation.getPrescriptionId() != null && !consultation.getPrescriptionId().isBlank()) {
            throw new InvalidOperationException("This consultation already has a prescription.");
        }

        if (!patientId.trim().equals(consultation.getPatientId())
                || !doctorId.trim().equals(consultation.getDoctorId())) {
            throw new InvalidOperationException("Patient or doctor does not match the consultation.");
        }

        List<PrescriptionItem> validItems = new ArrayList<>();
        for (PrescriptionItem item : items) {
            if (item == null) {
                throw new InvalidOperationException("Prescription item cannot be null.");
            }

            requireText(item.getMedicationId(), "Medication ID is required.");
            requireText(item.getMedicationName(), "Medication name is required.");
            requireText(item.getDosage(), "Dosage is required.");
            requireText(item.getFrequency(), "Frequency is required.");

            if (item.getDurationDays() <= 0) {
                throw new InvalidOperationException("Duration must be greater than 0 days.");
            }

            if (item.getQuantityRequested() <= 0) {
                throw new InvalidOperationException("Requested quantity must be greater than 0.");
            }

            validItems.add(item);
        }

        String prescriptionId = IdGenerator.nextId(PRESCRIPTION_ID_PREFIX, prescriptionRepo.findAll());
        Prescription prescription = new Prescription(
                prescriptionId,
                consultation.getId(),
                patientId.trim(),
                doctorId.trim(),
                validItems
        );

        prescriptionRepo.save(prescription);
        consultation.setPrescriptionId(prescriptionId);
        consultationRepo.save(consultation);

        return prescription;
    }

    public List<Consultation> getPatientMedicalHistory(String patientId) {
        requireText(patientId, "Patient ID is required.");
        String id = patientId.trim();

        List<Consultation> history = new ArrayList<>();
        for (Consultation c : consultationRepo.findAll()) {
            if (id.equals(c.getPatientId())) {
                history.add(c);
            }
        }

        history.sort((a, b) -> {
            if (a.getConsultationDate() == null && b.getConsultationDate() == null) {
                return 0;
            }
            if (a.getConsultationDate() == null) {
                return 1;
            }
            if (b.getConsultationDate() == null) {
                return -1;
            }
            return b.getConsultationDate().compareTo(a.getConsultationDate());
        });

        return history;
    }

    public List<Prescription> getPatientPrescriptions(String patientId) {
        requireText(patientId, "Patient ID is required.");
        String id = patientId.trim();

        List<Prescription> result = new ArrayList<>();
        for (Prescription p : prescriptionRepo.findAll()) {
            if (id.equals(p.getPatientId())) {
                result.add(p);
            }
        }

        result.sort((a, b) -> {
            if (a.getIssuedAt() == null && b.getIssuedAt() == null) {
                return 0;
            }
            if (a.getIssuedAt() == null) {
                return 1;
            }
            if (b.getIssuedAt() == null) {
                return -1;
            }
            return b.getIssuedAt().compareTo(a.getIssuedAt());
        });

        return result;
    }

    public Consultation getConsultationById(String id) {
        requireText(id, "Consultation ID is required.");
        String trimmedId = id.trim();

        return consultationRepo.findById(trimmedId)
                .orElseThrow(() -> new InvalidOperationException("Consultation not found: " + trimmedId));
    }

    public Consultation getConsultationByAppointmentId(String appointmentId) {
        requireText(appointmentId, "Appointment ID is required.");
        String trimmedId = appointmentId.trim();

        for (Consultation c : consultationRepo.findAll()) {
            if (trimmedId.equals(c.getAppointmentId())) {
                return c;
            }
        }

        throw new InvalidOperationException("No consultation found for appointment: " + trimmedId);
    }

    public Prescription getPrescriptionById(String id) {
        requireText(id, "Prescription ID is required.");
        String trimmedId = id.trim();

        return prescriptionRepo.findById(trimmedId)
                .orElseThrow(() -> new InvalidOperationException("Prescription not found: " + trimmedId));
    }

    public void updatePrescription(Prescription prescription) {
        if (prescription == null) {
            throw new InvalidOperationException("Prescription cannot be null.");
        }

        requireText(prescription.getId(), "Prescription ID is required.");
        String trimmedId = prescription.getId().trim();
        Prescription existing = getPrescriptionById(trimmedId);

        if (!Objects.equals(existing.getConsultationId(), prescription.getConsultationId())
                || !Objects.equals(existing.getPatientId(), prescription.getPatientId())
                || !Objects.equals(existing.getDoctorId(), prescription.getDoctorId())) {
            throw new InvalidOperationException("Cannot change prescription consultation, patient, or doctor links.");
        }

        prescription.setId(trimmedId);
        prescriptionRepo.save(prescription);
    }

    public List<Consultation> getAllConsultations() {
        return consultationRepo.findAll();
    }

    public List<Prescription> getAllPrescriptions() {
        return prescriptionRepo.findAll();
    }

    public void deleteConsultation(String consultationId) {
        requireText(consultationId, "Consultation ID is required.");
        consultationRepo.deleteById(consultationId.trim());
    }

    public void deletePrescription(String prescriptionId) {
        requireText(prescriptionId, "Prescription ID is required.");
        String trimmedId = prescriptionId.trim();
        prescriptionRepo.findById(trimmedId).ifPresent(rx -> {
            prescriptionRepo.deleteById(trimmedId);
            if (rx.getConsultationId() != null && !rx.getConsultationId().isBlank()) {
                consultationRepo.findById(rx.getConsultationId()).ifPresent(c -> {
                    if (trimmedId.equals(c.getPrescriptionId())) {
                        c.setPrescriptionId(null);
                        consultationRepo.save(c);
                    }
                });
            }
        });
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new InvalidOperationException(message);
        }
    }
}

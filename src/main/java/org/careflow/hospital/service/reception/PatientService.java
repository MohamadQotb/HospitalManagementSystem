package org.careflow.hospital.service.reception;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.util.IdGenerator;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class PatientService {
    private static final String PATIENT_ID_PREFIX = "P";

    private final DataRepository<Patient> patientRepo;
    private final EventPublisher eventPublisher;

    public PatientService(DataRepository<Patient> patientRepo) {
        this(patientRepo, new EventPublisher());
    }

    public PatientService(DataRepository<Patient> patientRepo, EventPublisher eventPublisher) {
        this.patientRepo = Objects.requireNonNull(patientRepo, "patientRepo must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
    }

    public Patient registerPatient(Patient patient) {
        validatePatient(patient);
        String phone = patient.getPhone().trim();
        ensurePhoneAvailable(phone, null);

        patient.setPhone(phone);
        patient.setFullName(patient.getFullName().trim());
        if (isBlank(patient.getId())) {
            patient.setId(IdGenerator.nextId(PATIENT_ID_PREFIX, patientRepo.findAll()));
        } else {
            String id = patient.getId().trim();
            if (patientRepo.findById(id).isPresent()) {
                throw new InvalidOperationException("Patient ID already exists: " + id);
            }
            patient.setId(id);
        }
        patient.setActive(true);
        patientRepo.save(patient);
        eventPublisher.publish(new HospitalEvent(
                EventType.PATIENT_REGISTERED, "Patient registered: " + patient.getFullName(), patient.getId()));
        return patient;
    }

    public void updatePatient(Patient patient) {
        validatePatient(patient);
        if (isBlank(patient.getId())) {
            throw new InvalidOperationException("Patient ID is required.");
        }
        String id = patient.getId().trim();
        Patient existing = getPatientById(id);
        String phone = patient.getPhone().trim();
        ensurePhoneAvailable(phone, id);

        patient.setId(existing.getId());
        patient.setFullName(patient.getFullName().trim());
        patient.setPhone(phone);
        patient.setActive(existing.isActive());
        patientRepo.save(patient);
    }

    public Patient getPatientById(String id) {
        if (isBlank(id)) {
            throw new InvalidOperationException("Patient ID is required.");
        }
        String normalizedId = id.trim();
        return patientRepo.findById(normalizedId)
                .orElseThrow(() -> new InvalidOperationException("Patient not found: " + normalizedId));
    }

    public List<Patient> searchPatients(String keyword) {
        if (isBlank(keyword)) {
            return List.of();
        }
        String query = keyword.trim().toLowerCase(Locale.ROOT);
        return patientRepo.findAll().stream()
                .filter(patient -> contains(patient.getId(), query)
                        || contains(patient.getFullName(), query)
                        || contains(patient.getPhone(), query))
                .toList();
    }

    public List<Patient> getAllPatients() {
        return patientRepo.findAll();
    }

    private void validatePatient(Patient patient) {
        if (patient == null) {
            throw new InvalidOperationException("Patient details are required.");
        }
        if (isBlank(patient.getFullName())) {
            throw new InvalidOperationException("Patient full name is required.");
        }
        if (isBlank(patient.getPhone())) {
            throw new InvalidOperationException("Patient phone number is required.");
        }
    }

    private void ensurePhoneAvailable(String phone, String excludedPatientId) {
        boolean duplicate = patientRepo.findAll().stream()
                .filter(existing -> existing.getPhone() != null)
                .anyMatch(existing -> existing.getPhone().trim().equals(phone)
                        && !Objects.equals(existing.getId(), excludedPatientId));
        if (duplicate) {
            throw new InvalidOperationException("A patient with this phone number is already registered.");
        }
    }

    private boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
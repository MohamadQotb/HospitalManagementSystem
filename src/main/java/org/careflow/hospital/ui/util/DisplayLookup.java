package org.careflow.hospital.ui.util;

import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.model.User;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Resolves entity IDs into human-readable display names using {@link HospitalFacade} services
 * so tables and forms never show raw IDs alone.
 */
public final class DisplayLookup {
    private static final String EMPTY_PLACEHOLDER = "—";

    private final HospitalFacade facade;

    public DisplayLookup(HospitalFacade facade) {
        this.facade = Objects.requireNonNull(facade, "HospitalFacade must not be null.");
    }

    public String patientName(String patientId) {
        if (isBlank(patientId)) {
            return EMPTY_PLACEHOLDER;
        }
        try {
            Patient patient = facade.getPatientService().getPatientById(patientId);
            return nonBlankOrFallback(patient.getFullName(), patientId);
        } catch (RuntimeException e) {
            return fallback(patientId);
        }
    }

    public String patientLabel(String patientId) {
        if (isBlank(patientId)) {
            return EMPTY_PLACEHOLDER;
        }
        String name = patientName(patientId);
        return name.contains(patientId.trim()) ? name : name + " (" + patientId.trim() + ")";
    }

    public String doctorName(String doctorId) {
        if (isBlank(doctorId)) {
            return EMPTY_PLACEHOLDER;
        }
        try {
            Doctor doctor = facade.getDoctorService().getDoctorById(doctorId);
            return nonBlankOrFallback(doctor.getFullName(), doctorId);
        } catch (RuntimeException e) {
            return fallback(doctorId);
        }
    }

    public String doctorLabel(String doctorId) {
        if (isBlank(doctorId)) {
            return EMPTY_PLACEHOLDER;
        }
        try {
            Doctor doctor = facade.getDoctorService().getDoctorById(doctorId);
            String name = nonBlankOrFallback(doctor.getFullName(), doctorId);
            if (!isBlank(doctor.getSpecialty())) {
                return name + " (" + doctor.getSpecialty().trim() + ")";
            }
            return name;
        } catch (RuntimeException e) {
            return fallback(doctorId);
        }
    }

    public String departmentName(String departmentId) {
        if (isBlank(departmentId)) {
            return EMPTY_PLACEHOLDER;
        }
        try {
            Department department = facade.getDepartmentService().getDepartmentById(departmentId);
            return nonBlankOrFallback(department.getName(), departmentId);
        } catch (RuntimeException e) {
            return fallback(departmentId);
        }
    }

    public String userName(String userId) {
        if (isBlank(userId)) {
            return EMPTY_PLACEHOLDER;
        }
        String normalized = userId.trim();
        try {
            return facade.getAuthService().getAllUsers().stream()
                    .filter(user -> user != null && normalized.equals(user.getId()))
                    .findFirst()
                    .map(user -> {
                        if (!isBlank(user.getFullName())) {
                            return user.getFullName().trim();
                        }
                        return nonBlankOrFallback(user.getUsername(), normalized);
                    })
                    .orElseGet(() -> fallback(normalized));
        } catch (RuntimeException e) {
            return fallback(normalized);
        }
    }

    public String medicationName(String medicationId) {
        if (isBlank(medicationId)) {
            return EMPTY_PLACEHOLDER;
        }
        try {
            Medication medication = facade.getPharmacyService().getMedicationById(medicationId);
            return nonBlankOrFallback(medication.getName(), medicationId);
        } catch (RuntimeException e) {
            return fallback(medicationId);
        }
    }

    public Map<String, String> patientNameMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (Patient patient : facade.getPatientService().getAllPatients()) {
            if (patient != null && !isBlank(patient.getId())) {
                map.put(patient.getId(), nonBlankOrFallback(patient.getFullName(), patient.getId()));
            }
        }
        return map;
    }

    public Map<String, String> doctorNameMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (Doctor doctor : facade.getDoctorService().getAllDoctors()) {
            if (doctor != null && !isBlank(doctor.getId())) {
                map.put(doctor.getId(), nonBlankOrFallback(doctor.getFullName(), doctor.getId()));
            }
        }
        return map;
    }

    public Map<String, String> departmentNameMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (Department dept : facade.getDepartmentService().getAllDepartments()) {
            if (dept != null && !isBlank(dept.getId())) {
                map.put(dept.getId(), nonBlankOrFallback(dept.getName(), dept.getId()));
            }
        }
        return map;
    }

    public Map<String, String> userNameMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (User user : facade.getAuthService().getAllUsers()) {
            if (user != null && !isBlank(user.getId())) {
                String label = !isBlank(user.getFullName())
                        ? user.getFullName().trim()
                        : nonBlankOrFallback(user.getUsername(), user.getId());
                map.put(user.getId(), label);
            }
        }
        return map;
    }

    public Map<String, String> medicationNameMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (Medication med : facade.getPharmacyService().getAllMedications()) {
            if (med != null && !isBlank(med.getId())) {
                map.put(med.getId(), nonBlankOrFallback(med.getName(), med.getId()));
            }
        }
        return map;
    }

    private static String nonBlankOrFallback(String value, String id) {
        return isBlank(value) ? fallback(id) : value.trim();
    }

    private static String fallback(String id) {
        return "Unknown (" + id.trim() + ")";
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

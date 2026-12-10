// Appointment.java
package org.careflow.hospital.model;

import java.time.LocalDate;
import java.time.LocalTime;

public class Appointment implements Identifiable {
    private String id;
    private String patientId;
    private String doctorId;
    private String departmentId;
    private LocalDate date;
    private LocalTime timeSlot;
    private AppointmentStatus status;
    private String notes;

    public Appointment() {}

    public Appointment(String id, String patientId, String doctorId, String departmentId,
                       LocalDate date, LocalTime timeSlot, String notes) {
        this.id = id;
        this.patientId = patientId;
        this.doctorId = doctorId;
        this.departmentId = departmentId;
        this.date = date;
        this.timeSlot = timeSlot;
        this.status = AppointmentStatus.BOOKED;
        this.notes = notes;
    }

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPatientId() { return patientId; }
    public void setPatientId(String patientId) { this.patientId = patientId; }
    public String getDoctorId() { return doctorId; }
    public void setDoctorId(String doctorId) { this.doctorId = doctorId; }
    public String getDepartmentId() { return departmentId; }
    public void setDepartmentId(String departmentId) { this.departmentId = departmentId; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public LocalTime getTimeSlot() { return timeSlot; }
    public void setTimeSlot(LocalTime timeSlot) { this.timeSlot = timeSlot; }
    public AppointmentStatus getStatus() { return status; }
    public void setStatus(AppointmentStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
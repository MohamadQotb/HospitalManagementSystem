// QueueEntry.java
package org.careflow.hospital.model;

import java.time.LocalDateTime;

public class QueueEntry implements Identifiable {
    private String id;
    private String appointmentId;
    private String patientId;
    private String doctorId;
    private String token;
    private PriorityLevel priority;
    private LocalDateTime checkInTime;
    private QueueStatus status;

    public QueueEntry() {}

    public QueueEntry(String id, String appointmentId, String patientId, String doctorId,
                      String token, PriorityLevel priority) {
        this.id = id;
        this.appointmentId = appointmentId;
        this.patientId = patientId;
        this.doctorId = doctorId;
        this.token = token;
        this.priority = priority;
        this.checkInTime = LocalDateTime.now();
        this.status = QueueStatus.WAITING;
    }

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getAppointmentId() { return appointmentId; }
    public void setAppointmentId(String appointmentId) { this.appointmentId = appointmentId; }
    public String getPatientId() { return patientId; }
    public void setPatientId(String patientId) { this.patientId = patientId; }
    public String getDoctorId() { return doctorId; }
    public void setDoctorId(String doctorId) { this.doctorId = doctorId; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public PriorityLevel getPriority() { return priority; }
    public void setPriority(PriorityLevel priority) { this.priority = priority; }
    public LocalDateTime getCheckInTime() { return checkInTime; }
    public void setCheckInTime(LocalDateTime checkInTime) { this.checkInTime = checkInTime; }
    public QueueStatus getStatus() { return status; }
    public void setStatus(QueueStatus status) { this.status = status; }
}
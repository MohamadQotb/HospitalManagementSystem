// Doctor.java
package org.careflow.hospital.model;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

public class Doctor implements Identifiable {
    private String id;
    private String userId;
    private String fullName;
    private String phone;
    private String departmentId;
    private String specialty;
    private Set<DayOfWeek> workingDays = new HashSet<>();
    private LocalTime shiftStart;
    private LocalTime shiftEnd;
    private int slotDurationMinutes;
    private double consultationFee;
    private boolean active;

    public Doctor() {}

    public Doctor(String id, String userId, String fullName, String phone, String departmentId,
                  String specialty, Set<DayOfWeek> workingDays, LocalTime shiftStart,
                  LocalTime shiftEnd, int slotDurationMinutes, double consultationFee) {
        this.id = id;
        this.userId = userId;
        this.fullName = fullName;
        this.phone = phone;
        this.departmentId = departmentId;
        this.specialty = specialty;
        this.workingDays = workingDays;
        this.shiftStart = shiftStart;
        this.shiftEnd = shiftEnd;
        this.slotDurationMinutes = slotDurationMinutes;
        this.consultationFee = consultationFee;
        this.active = true;
    }

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getDepartmentId() { return departmentId; }
    public void setDepartmentId(String departmentId) { this.departmentId = departmentId; }
    public String getSpecialty() { return specialty; }
    public void setSpecialty(String specialty) { this.specialty = specialty; }
    public Set<DayOfWeek> getWorkingDays() { return workingDays; }
    public void setWorkingDays(Set<DayOfWeek> workingDays) { this.workingDays = workingDays; }
    public LocalTime getShiftStart() { return shiftStart; }
    public void setShiftStart(LocalTime shiftStart) { this.shiftStart = shiftStart; }
    public LocalTime getShiftEnd() { return shiftEnd; }
    public void setShiftEnd(LocalTime shiftEnd) { this.shiftEnd = shiftEnd; }
    public int getSlotDurationMinutes() { return slotDurationMinutes; }
    public void setSlotDurationMinutes(int slotDurationMinutes) { this.slotDurationMinutes = slotDurationMinutes; }
    public double getConsultationFee() { return consultationFee; }
    public void setConsultationFee(double consultationFee) { this.consultationFee = consultationFee; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
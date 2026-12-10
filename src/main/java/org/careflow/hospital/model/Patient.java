// Patient.java
package org.careflow.hospital.model;

import java.time.LocalDate;
import java.time.Period;

public class Patient implements Identifiable {
    private String id;
    private String fullName;
    private String phone;
    private String address;
    private LocalDate dateOfBirth;
    private String emergencyContact;
    private String allergies;
    private boolean active;

    public Patient() {}

    public Patient(String id, String fullName, String phone, String address,
                   LocalDate dateOfBirth, String emergencyContact, String allergies) {
        this.id = id;
        this.fullName = fullName;
        this.phone = phone;
        this.address = address;
        this.dateOfBirth = dateOfBirth;
        this.emergencyContact = emergencyContact;
        this.allergies = allergies;
        this.active = true;
    }

    public int getAge() {
        return dateOfBirth != null ? Period.between(dateOfBirth, LocalDate.now()).getYears() : 0;
    }

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public String getEmergencyContact() { return emergencyContact; }
    public void setEmergencyContact(String emergencyContact) { this.emergencyContact = emergencyContact; }
    public String getAllergies() { return allergies; }
    public void setAllergies(String allergies) { this.allergies = allergies; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
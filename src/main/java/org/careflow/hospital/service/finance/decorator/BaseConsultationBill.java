package org.careflow.hospital.service.finance.decorator;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.InvoiceItem;

import java.util.ArrayList;
import java.util.List;

public class BaseConsultationBill implements Billable {
    private final String description;
    private final double consultationFee;

    public BaseConsultationBill(double consultationFee) {
        this("Consultation Fee", consultationFee);
    }

    public BaseConsultationBill(Doctor doctor) {
        if (doctor == null) {
            throw new InvalidOperationException("Doctor cannot be null.");
        }
        if (Double.isNaN(doctor.getConsultationFee()) || doctor.getConsultationFee() < 0) {
            throw new InvalidOperationException("Consultation fee cannot be negative.");
        }
        String doctorName = doctor.getFullName();
        this.description = (doctorName != null && !doctorName.isBlank())
                ? "Consultation - Dr. " + doctorName
                : "Consultation Fee";
        this.consultationFee = doctor.getConsultationFee();
    }

    public BaseConsultationBill(String description, double consultationFee) {
        if (description == null || description.isBlank()) {
            throw new InvalidOperationException("Consultation description cannot be empty.");
        }
        if (Double.isNaN(consultationFee) || consultationFee < 0) {
            throw new InvalidOperationException("Consultation fee cannot be negative.");
        }
        this.description = description;
        this.consultationFee = consultationFee;
    }

    @Override
    public double calculateTotal() {
        return consultationFee;
    }

    @Override
    public List<InvoiceItem> getItems() {
        List<InvoiceItem> items = new ArrayList<>();
        items.add(new InvoiceItem(description, 1, consultationFee));
        return items;
    }

    public String getDescription() {
        return description;
    }

    public double getConsultationFee() {
        return consultationFee;
    }
}

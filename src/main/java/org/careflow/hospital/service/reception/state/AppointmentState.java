package org.careflow.hospital.service.reception.state;

import org.careflow.hospital.model.Appointment;

public interface AppointmentState {
    void checkIn(Appointment appointment);
    void startConsultation(Appointment appointment);
    void complete(Appointment appointment);
    void cancel(Appointment appointment);
    void markNoShow(Appointment appointment);
}
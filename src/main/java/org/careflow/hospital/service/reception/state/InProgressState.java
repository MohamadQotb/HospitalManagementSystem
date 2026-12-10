package org.careflow.hospital.service.reception.state;

import org.careflow.hospital.model.Appointment;

public class InProgressState implements AppointmentState {
    @Override
    public void checkIn(Appointment appointment) {
    }

    @Override
    public void startConsultation(Appointment appointment) {
    }

    @Override
    public void complete(Appointment appointment) {
    }

    @Override
    public void cancel(Appointment appointment) {
    }

    @Override
    public void markNoShow(Appointment appointment) {
    }
}

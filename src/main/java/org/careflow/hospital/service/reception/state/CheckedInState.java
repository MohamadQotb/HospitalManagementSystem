package org.careflow.hospital.service.reception.state;

import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;

public class CheckedInState extends BaseAppointmentState {
    @Override
    public void startConsultation(Appointment appointment) {
        transition(appointment, AppointmentStatus.IN_PROGRESS);
    }

    @Override
    public void cancel(Appointment appointment) {
        transition(appointment, AppointmentStatus.CANCELLED);
    }

    @Override
    public void markNoShow(Appointment appointment) {
        transition(appointment, AppointmentStatus.NO_SHOW);
    }
}

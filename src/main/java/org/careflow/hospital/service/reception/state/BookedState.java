package org.careflow.hospital.service.reception.state;

import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;

public class BookedState extends BaseAppointmentState {
    @Override
    public void checkIn(Appointment appointment) {
        transition(appointment, AppointmentStatus.CHECKED_IN);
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

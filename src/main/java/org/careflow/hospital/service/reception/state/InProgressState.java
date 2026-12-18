package org.careflow.hospital.service.reception.state;

import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;

public class InProgressState extends BaseAppointmentState {
    @Override
    public void complete(Appointment appointment) {
        transition(appointment, AppointmentStatus.COMPLETED);
    }
}

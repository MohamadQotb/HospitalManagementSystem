package org.careflow.hospital.service.reception.state;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.exception.InvalidStateTransitionException;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;

abstract class BaseAppointmentState implements AppointmentState {
    protected void transition(Appointment appointment, AppointmentStatus target) {
        if (appointment == null) {
            throw new InvalidOperationException("Appointment is required.");
        }
        appointment.setStatus(target);
    }

    protected void reject(String action) {
        throw new InvalidStateTransitionException(
                "Cannot " + action + " an appointment in this state.");
    }

    @Override public void checkIn(Appointment appointment) { reject("check in"); }
    @Override public void startConsultation(Appointment appointment) { reject("start consultation for"); }
    @Override public void complete(Appointment appointment) { reject("complete"); }
    @Override public void cancel(Appointment appointment) { reject("cancel"); }
    @Override public void markNoShow(Appointment appointment) { reject("mark as no-show"); }
}

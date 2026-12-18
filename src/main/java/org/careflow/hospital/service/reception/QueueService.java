package org.careflow.hospital.service.reception;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.model.QueueStatus;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.service.reception.strategy.QueueOrderingStrategy;
import org.careflow.hospital.util.IdGenerator;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class QueueService {
    private static final String QUEUE_ID_PREFIX = "QUE";
    private static final String TOKEN_PREFIX = "A-";

    private final DataRepository<QueueEntry> queueRepo;
    private final EventPublisher eventPublisher;
    private QueueOrderingStrategy orderingStrategy;

    public QueueService(DataRepository<QueueEntry> queueRepo, EventPublisher eventPublisher,
                        QueueOrderingStrategy initialStrategy) {
        this.queueRepo = Objects.requireNonNull(queueRepo, "queueRepo must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
        this.orderingStrategy = Objects.requireNonNull(initialStrategy, "initialStrategy must not be null");
    }

    public void setOrderingStrategy(QueueOrderingStrategy strategy) {
        this.orderingStrategy = Objects.requireNonNull(strategy, "strategy must not be null");
    }

    public QueueEntry checkInPatient(String appointmentId, String patientId, String doctorId, PriorityLevel priority) {
        requireText(appointmentId, "Appointment ID is required.");
        requireText(patientId, "Patient ID is required.");
        requireText(doctorId, "Doctor ID is required.");
        if (priority == null) {
            throw new InvalidOperationException("Queue priority is required.");
        }
        String normalizedAppointmentId = appointmentId.trim();
        String normalizedPatientId = patientId.trim();
        String normalizedDoctorId = doctorId.trim();
        boolean alreadyQueued = queueRepo.findAll().stream()
                .anyMatch(entry -> Objects.equals(entry.getAppointmentId(), normalizedAppointmentId)
                        && entry.getStatus() != QueueStatus.NO_SHOW
                        && entry.getStatus() != QueueStatus.COMPLETED);
        if (alreadyQueued) {
            throw new InvalidOperationException("This appointment already has an active queue entry.");
        }

        List<QueueEntry> entries = queueRepo.findAll();
        String id = IdGenerator.nextId(QUEUE_ID_PREFIX, entries);
        String token = nextToken(entries);
        QueueEntry entry = new QueueEntry(id, normalizedAppointmentId, normalizedPatientId, normalizedDoctorId, token, priority);
        queueRepo.save(entry);
        eventPublisher.publish(new HospitalEvent(EventType.QUEUE_UPDATED,
                "Patient checked into the queue with token " + token + ".", entry.getId()));
        return entry;
    }

    public QueueEntry callNextPatient(String doctorId) {
        requireText(doctorId, "Doctor ID is required.");
        String normalizedDoctorId = doctorId.trim();
        List<QueueEntry> waiting = queueRepo.findAll().stream()
                .filter(entry -> normalizedDoctorId.equals(entry.getDoctorId()))
                .filter(entry -> entry.getStatus() == QueueStatus.WAITING)
                .toList();
        QueueEntry next = orderingStrategy.selectNext(waiting)
                .orElseThrow(() -> new InvalidOperationException(
                        "There are no patients waiting for doctor " + normalizedDoctorId + "."));
        next.setStatus(QueueStatus.CALLED);
        queueRepo.save(next);
        eventPublisher.publish(new HospitalEvent(EventType.PATIENT_CALLED,
                "Patient with token " + next.getToken() + " has been called.", next.getId()));
        return next;
    }

    public void handleNoResponse(String queueEntryId) {
        QueueEntry entry = getQueueEntryById(queueEntryId);
        if (entry.getStatus() != QueueStatus.CALLED) {
            throw new InvalidOperationException("Only a called patient can be marked as no-show.");
        }
        entry.setStatus(QueueStatus.NO_SHOW);
        queueRepo.save(entry);
        eventPublisher.publish(new HospitalEvent(EventType.QUEUE_UPDATED,
                "Patient with token " + entry.getToken() + " was marked as no-show.", entry.getId()));
    }

    public List<QueueEntry> getDoctorQueue(String doctorId) {
        requireText(doctorId, "Doctor ID is required.");
        String normalizedDoctorId = doctorId.trim();
        List<QueueEntry> waiting = queueRepo.findAll().stream()
                .filter(entry -> normalizedDoctorId.equals(entry.getDoctorId()))
                .filter(entry -> entry.getStatus() == QueueStatus.WAITING)
                .toList();
        return orderingStrategy.sortQueue(waiting);
    }

    private QueueEntry getQueueEntryById(String queueEntryId) {
        requireText(queueEntryId, "Queue entry ID is required.");
        String id = queueEntryId.trim();
        return queueRepo.findById(id)
                .orElseThrow(() -> new InvalidOperationException("Queue entry not found: " + id));
    }

    private String nextToken(List<QueueEntry> entries) {
        int maxNumber = 0;
        LocalDate today = LocalDate.now();
        for (QueueEntry entry : entries) {
            if (entry.getCheckInTime() == null || !entry.getCheckInTime().toLocalDate().equals(today)
                    || entry.getToken() == null || !entry.getToken().startsWith(TOKEN_PREFIX)) {
                continue;
            }
            try {
                maxNumber = Math.max(maxNumber, Integer.parseInt(entry.getToken().substring(TOKEN_PREFIX.length())));
            } catch (NumberFormatException ignored) {
            }
        }
        return TOKEN_PREFIX + String.format(Locale.ROOT, "%03d", maxNumber + 1);
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new InvalidOperationException(message);
        }
    }
}
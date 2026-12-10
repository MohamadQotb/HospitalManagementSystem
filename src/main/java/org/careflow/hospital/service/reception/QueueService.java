package org.careflow.hospital.service.reception;

import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.service.reception.strategy.QueueOrderingStrategy;
import java.util.List;

public class QueueService {
    private final DataRepository<QueueEntry> queueRepo;
    private final EventPublisher eventPublisher;
    private QueueOrderingStrategy orderingStrategy;

    public QueueService(DataRepository<QueueEntry> queueRepo, EventPublisher eventPublisher, QueueOrderingStrategy initialStrategy) {
        this.queueRepo = queueRepo;
        this.eventPublisher = eventPublisher;
        this.orderingStrategy = initialStrategy;
    }

    public void setOrderingStrategy(QueueOrderingStrategy strategy) { this.orderingStrategy = strategy; }

    public QueueEntry checkInPatient(String appointmentId, String patientId, String doctorId, PriorityLevel priority) {
        // TODO: ولد Token زي A-014، ضيفه في الطابور بحالة WAITING وانشر حدث QUEUE_UPDATED[cite: 5]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public QueueEntry callNextPatient(String doctorId) {
        // TODO: استخدم orderingStrategy.selectNext() على مرضى الدكتور ده، غير حالته لـ CALLED وانشر PATIENT_CALLED[cite: 5]
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public void handleNoResponse(String queueEntryId) { /* TODO: غير الحالة لـ NO_SHOW أو أعده لآخر الطابور */ }
    public List<QueueEntry> getDoctorQueue(String doctorId) { /* TODO: رجع الطابور مرتب بالـ Strategy */ return null; }
}
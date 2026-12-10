package org.careflow.hospital.service.reception.strategy;

import org.careflow.hospital.model.QueueEntry;
import java.util.List;
import java.util.Optional;

public interface QueueOrderingStrategy {
    Optional<QueueEntry> selectNext(List<QueueEntry> waitingEntries);
    List<QueueEntry> sortQueue(List<QueueEntry> waitingEntries);
}
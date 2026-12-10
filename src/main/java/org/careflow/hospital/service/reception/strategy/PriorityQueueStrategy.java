package org.careflow.hospital.service.reception.strategy;

import org.careflow.hospital.model.QueueEntry;

import java.util.List;
import java.util.Optional;

public class PriorityQueueStrategy implements QueueOrderingStrategy {
    @Override
    public Optional<QueueEntry> selectNext(List<QueueEntry> waitingEntries) {
        throw new UnsupportedOperationException("Not implemented yet");
    }

    @Override
    public List<QueueEntry> sortQueue(List<QueueEntry> waitingEntries) {
        throw new UnsupportedOperationException("Not implemented yet");
    }
}

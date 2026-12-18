package org.careflow.hospital.service.reception.strategy;

import org.careflow.hospital.model.QueueEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class FifoQueueStrategy implements QueueOrderingStrategy {
    @Override
    public Optional<QueueEntry> selectNext(List<QueueEntry> waitingEntries) {
        return sortQueue(waitingEntries).stream().findFirst();
    }

    @Override
    public List<QueueEntry> sortQueue(List<QueueEntry> waitingEntries) {
        Objects.requireNonNull(waitingEntries, "waitingEntries must not be null");
        List<QueueEntry> sorted = new ArrayList<>(waitingEntries);
        sorted.sort(Comparator.comparing(
                QueueEntry::getCheckInTime,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return sorted;
    }
}
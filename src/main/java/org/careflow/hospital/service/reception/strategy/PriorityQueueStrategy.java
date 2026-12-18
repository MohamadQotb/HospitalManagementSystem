package org.careflow.hospital.service.reception.strategy;

import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class PriorityQueueStrategy implements QueueOrderingStrategy {
    private static final Comparator<QueueEntry> FIFO_ORDER = Comparator.comparing(
            QueueEntry::getCheckInTime,
            Comparator.nullsLast(Comparator.naturalOrder()));

    @Override
    public Optional<QueueEntry> selectNext(List<QueueEntry> waitingEntries) {
        return sortQueue(waitingEntries).stream().findFirst();
    }

    @Override
    public List<QueueEntry> sortQueue(List<QueueEntry> waitingEntries) {
        Objects.requireNonNull(waitingEntries, "waitingEntries must not be null");
        List<QueueEntry> sorted = new ArrayList<>(waitingEntries);
        sorted.sort(Comparator
                .comparingInt((QueueEntry entry) -> priorityWeight(entry.getPriority()))
                .reversed()
                .thenComparing(FIFO_ORDER));
        return sorted;
    }

    private int priorityWeight(PriorityLevel priority) {
        return priority == null ? PriorityLevel.NORMAL.getWeight() : priority.getWeight();
    }
}
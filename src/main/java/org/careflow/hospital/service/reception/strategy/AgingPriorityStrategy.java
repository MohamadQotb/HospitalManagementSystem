package org.careflow.hospital.service.reception.strategy;

import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class AgingPriorityStrategy implements QueueOrderingStrategy {
    private static final long MINUTES_PER_PRIORITY_LEVEL = 30;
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
        LocalDateTime now = LocalDateTime.now();
        List<QueueEntry> sorted = new ArrayList<>(waitingEntries);
        sorted.sort(Comparator
                .comparingInt((QueueEntry entry) -> effectivePriority(entry, now))
                .reversed()
                .thenComparing(FIFO_ORDER));
        return sorted;
    }

    private int effectivePriority(QueueEntry entry, LocalDateTime now) {
        int base = entry.getPriority() == null
                ? PriorityLevel.NORMAL.getWeight()
                : entry.getPriority().getWeight();
        LocalDateTime checkInTime = entry.getCheckInTime();
        if (checkInTime == null || checkInTime.isAfter(now)) {
            return base;
        }

        long waitedMinutes = Duration.between(checkInTime, now).toMinutes();
        long ageBoost = waitedMinutes / MINUTES_PER_PRIORITY_LEVEL;
        return (int) Math.min(PriorityLevel.URGENT.getWeight(), base + ageBoost);
    }
}
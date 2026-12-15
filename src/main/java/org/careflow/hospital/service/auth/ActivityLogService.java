package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.util.IdGenerator;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Listens to hospital domain events and persists them as ordered activity logs.
 */
public class ActivityLogService implements HospitalEventListener {
    private static final String LOG_ID_PREFIX = "LOG";

    private static final Comparator<ActivityLog> LATEST_FIRST_COMPARATOR =
            Comparator.comparing(ActivityLog::getTimestamp, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparingInt(ActivityLogService::extractIdSequenceDescending)
                    .thenComparing(ActivityLog::getId, Comparator.nullsLast(Comparator.reverseOrder()));

    private final DataRepository<ActivityLog> logRepo;

    public ActivityLogService(DataRepository<ActivityLog> logRepo) {
        if (logRepo == null) {
            throw new InvalidOperationException("Activity log repository must not be null.");
        }
        this.logRepo = logRepo;
    }

    @Override
    public void onEvent(HospitalEvent event) {
        if (event == null) {
            throw new InvalidOperationException("Hospital event must not be null.");
        }

        String baseMessage = isBlank(event.getMessage()) ? "System event" : event.getMessage().trim();
        String description = isBlank(event.getReferenceId())
                ? baseMessage
                : baseMessage + " [Ref: " + event.getReferenceId().trim() + "]";

        LocalDateTime timestamp = event.getTimestamp() != null ? event.getTimestamp() : LocalDateTime.now();
        String id = IdGenerator.nextId(LOG_ID_PREFIX, logRepo.findAll());

        ActivityLog log = new ActivityLog(id, event.getType(), description, timestamp);
        logRepo.save(log);
    }

    public List<ActivityLog> getRecentActivities(int limit) {
        if (limit <= 0) {
            throw new InvalidOperationException("Limit must be greater than zero.");
        }
        return logRepo.findAll().stream()
                .sorted(LATEST_FIRST_COMPARATOR)
                .limit(limit)
                .toList();
    }

    public List<ActivityLog> getAllActivities() {
        return logRepo.findAll().stream()
                .sorted(LATEST_FIRST_COMPARATOR)
                .toList();
    }

    public List<ActivityLog> getActivitiesByType(EventType type) {
        if (type == null) {
            throw new InvalidOperationException("Event type is required.");
        }
        return logRepo.findAll().stream()
                .filter(log -> log.getEventType() == type)
                .sorted(LATEST_FIRST_COMPARATOR)
                .toList();
    }

    private static int extractIdSequenceDescending(ActivityLog log) {
        if (log == null || log.getId() == null) {
            return 0;
        }
        String id = log.getId().trim();
        int dashIndex = id.lastIndexOf('-');
        if (dashIndex < 0 || dashIndex == id.length() - 1) {
            return 0;
        }
        try {
            return -Integer.parseInt(id.substring(dashIndex + 1));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

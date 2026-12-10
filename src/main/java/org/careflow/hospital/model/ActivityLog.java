// ActivityLog.java
package org.careflow.hospital.model;

import org.careflow.hospital.observer.EventType;
import java.time.LocalDateTime;

public class ActivityLog implements Identifiable {
    private String id;
    private EventType eventType;
    private String description;
    private LocalDateTime timestamp;

    public ActivityLog() {}

    public ActivityLog(String id, EventType eventType, String description, LocalDateTime timestamp) {
        this.id = id;
        this.eventType = eventType;
        this.description = description;
        this.timestamp = timestamp;
    }

    @Override public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public EventType getEventType() { return eventType; }
    public void setEventType(EventType eventType) { this.eventType = eventType; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
}
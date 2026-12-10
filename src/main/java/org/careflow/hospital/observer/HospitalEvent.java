package org.careflow.hospital.observer;

import java.time.LocalDateTime;

public class HospitalEvent {
    private final EventType type;
    private final String message;
    private final String referenceId;
    private final LocalDateTime timestamp;

    public HospitalEvent(EventType type, String message, String referenceId) {
        this.type = type;
        this.message = message;
        this.referenceId = referenceId;
        this.timestamp = LocalDateTime.now();
    }

    public EventType getType() { return type; }
    public String getMessage() { return message; }
    public String getReferenceId() { return referenceId; }
    public LocalDateTime getTimestamp() { return timestamp; }
}
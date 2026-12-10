package org.careflow.hospital.observer;

import java.util.ArrayList;
import java.util.List;

public class EventPublisher {
    private final List<HospitalEventListener> listeners = new ArrayList<>();

    public void subscribe(HospitalEventListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void unsubscribe(HospitalEventListener listener) {
        listeners.remove(listener);
    }

    public void publish(HospitalEvent event) {
        for (HospitalEventListener listener : new ArrayList<>(listeners)) {
            listener.onEvent(event);
        }
    }
}
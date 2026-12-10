package org.careflow.hospital.service.auth;

import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.repository.DataRepository;
import java.util.List;
import java.util.UUID;

public class ActivityLogService implements HospitalEventListener {
    private final DataRepository<ActivityLog> logRepo;

    public ActivityLogService(DataRepository<ActivityLog> logRepo) {
        this.logRepo = logRepo;
    }

    @Override
    public void onEvent(HospitalEvent event) {
        ActivityLog log = new ActivityLog(UUID.randomUUID().toString(), event.getType(), event.getMessage(), event.getTimestamp());
        logRepo.save(log);
    }

    public List<ActivityLog> getRecentActivities(int limit) {
        // TODO: رتب الأحداث من الأحدث للأقدم ورجع آخر limit عناصر
        throw new UnsupportedOperationException("Not implemented yet");
    }
}
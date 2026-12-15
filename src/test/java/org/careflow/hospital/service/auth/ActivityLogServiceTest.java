package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.observer.EventPublisher;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.repository.DataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ActivityLogServiceTest {

    private InMemoryActivityLogRepository logRepo;
    private ActivityLogService activityLogService;

    @BeforeEach
    void setUp() {
        logRepo = new InMemoryActivityLogRepository();
        activityLogService = new ActivityLogService(logRepo);
    }

    @Nested
    class InitializationTests {

        @Test
        void constructor_nullRepository_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> new ActivityLogService(null));
        }
    }

    @Nested
    class OnEventTests {

        @Test
        void onEvent_withoutReferenceId_generatesSequentialIdAndSavesLog() {
            HospitalEvent event = new HospitalEvent(
                    EventType.PATIENT_REGISTERED,
                    "  New patient registered  ",
                    null
            );

            activityLogService.onEvent(event);

            List<ActivityLog> logs = activityLogService.getAllActivities();
            assertEquals(1, logs.size());
            ActivityLog saved = logs.get(0);
            assertEquals("LOG-1001", saved.getId());
            assertEquals(EventType.PATIENT_REGISTERED, saved.getEventType());
            assertEquals("New patient registered", saved.getDescription());
            assertNotNull(saved.getTimestamp());
        }

        @Test
        void onEvent_withReferenceId_appendsReferenceToDescription() {
            activityLogService.onEvent(new HospitalEvent(
                    EventType.PATIENT_REGISTERED,
                    "First event",
                    null
            ));
            activityLogService.onEvent(new HospitalEvent(
                    EventType.APPOINTMENT_BOOKED,
                    "Appointment booked",
                    " APT-1005 "
            ));

            List<ActivityLog> logs = activityLogService.getAllActivities();
            assertEquals(2, logs.size());
            assertEquals("LOG-1002", logs.get(0).getId());
            assertEquals("Appointment booked [Ref: APT-1005]", logs.get(0).getDescription());
        }

        @Test
        void onEvent_nullEvent_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> activityLogService.onEvent(null));
        }

        @Test
        void onEvent_blankMessage_usesDefaultDescription() {
            activityLogService.onEvent(new HospitalEvent(
                    EventType.LOW_STOCK_ALERT,
                    "   ",
                    "MED-1001"
            ));

            ActivityLog saved = activityLogService.getAllActivities().get(0);
            assertEquals("System event [Ref: MED-1001]", saved.getDescription());
        }
    }

    @Nested
    class QueryAndOrderingTests {

        @Test
        void getRecentActivities_ordersByTimestampDescendingWithIdTieBreaker() {
            LocalDateTime sameTime = LocalDateTime.of(2026, 12, 15, 10, 0, 0);
            logRepo.save(new ActivityLog("LOG-1001", EventType.PATIENT_REGISTERED, "First", sameTime));
            logRepo.save(new ActivityLog("LOG-1002", EventType.APPOINTMENT_BOOKED, "Second", sameTime));
            logRepo.save(new ActivityLog("LOG-1003", EventType.PAYMENT_RECEIVED, "Third", sameTime));
            logRepo.save(new ActivityLog("LOG-1004", EventType.CONSULTATION_COMPLETED, "Older", sameTime.minusMinutes(5)));

            List<ActivityLog> recent = activityLogService.getRecentActivities(3);
            assertEquals(3, recent.size());
            assertEquals("LOG-1003", recent.get(0).getId());
            assertEquals("LOG-1002", recent.get(1).getId());
            assertEquals("LOG-1001", recent.get(2).getId());
        }

        @Test
        void getRecentActivities_limitLargerThanSize_returnsAllAvailable() {
            activityLogService.onEvent(new HospitalEvent(EventType.PATIENT_REGISTERED, "One", null));
            activityLogService.onEvent(new HospitalEvent(EventType.PAYMENT_RECEIVED, "Two", null));

            List<ActivityLog> recent = activityLogService.getRecentActivities(10);
            assertEquals(2, recent.size());
        }

        @Test
        void getRecentActivities_nonPositiveLimit_throwsInvalidOperationException() {
            assertThrows(InvalidOperationException.class, () -> activityLogService.getRecentActivities(0));
            assertThrows(InvalidOperationException.class, () -> activityLogService.getRecentActivities(-3));
        }

        @Test
        void getActivitiesByType_filtersAndOrdersCorrectly() {
            LocalDateTime base = LocalDateTime.of(2026, 12, 15, 9, 0);
            logRepo.save(new ActivityLog("LOG-1001", EventType.PAYMENT_RECEIVED, "Pay 1", base));
            logRepo.save(new ActivityLog("LOG-1002", EventType.APPOINTMENT_BOOKED, "Apt 1", base.plusMinutes(1)));
            logRepo.save(new ActivityLog("LOG-1003", EventType.PAYMENT_RECEIVED, "Pay 2", base.plusMinutes(2)));

            List<ActivityLog> payments = activityLogService.getActivitiesByType(EventType.PAYMENT_RECEIVED);
            assertEquals(2, payments.size());
            assertEquals("LOG-1003", payments.get(0).getId());
            assertEquals("LOG-1001", payments.get(1).getId());

            assertThrows(InvalidOperationException.class, () -> activityLogService.getActivitiesByType(null));
        }
    }

    @Nested
    class ObserverIntegrationTests {

        @Test
        void eventPublisher_subscribeAndPublish_logsEventsInOrderAndRespectsUnsubscribe() {
            EventPublisher publisher = new EventPublisher();
            publisher.subscribe(activityLogService);

            publisher.publish(new HospitalEvent(EventType.PATIENT_REGISTERED, "Patient added", "PAT-1001"));
            publisher.publish(new HospitalEvent(EventType.APPOINTMENT_BOOKED, "Visit booked", "APT-1001"));
            publisher.publish(new HospitalEvent(EventType.PAYMENT_RECEIVED, "Invoice paid", "INV-1001"));

            List<ActivityLog> all = activityLogService.getAllActivities();
            assertEquals(3, all.size());
            assertEquals("LOG-1003", all.get(0).getId());
            assertEquals(EventType.PAYMENT_RECEIVED, all.get(0).getEventType());
            assertEquals("Invoice paid [Ref: INV-1001]", all.get(0).getDescription());

            publisher.unsubscribe(activityLogService);
            publisher.publish(new HospitalEvent(EventType.QUEUE_UPDATED, "Should not be logged", "Q-1"));

            assertEquals(3, activityLogService.getAllActivities().size());
        }
    }

    private static class InMemoryActivityLogRepository implements DataRepository<ActivityLog> {
        private final Map<String, ActivityLog> store = new LinkedHashMap<>();

        @Override
        public void save(ActivityLog entity) {
            store.put(entity.getId(), entity);
        }

        @Override
        public Optional<ActivityLog> findById(String id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<ActivityLog> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public boolean deleteById(String id) {
            return store.remove(id) != null;
        }
    }
}

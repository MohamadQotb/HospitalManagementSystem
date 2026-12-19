package org.careflow.hospital.service.finance;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.InvoiceStatus;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.model.Payment;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.model.QueueStatus;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.service.auth.ActivityLogService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;


public class ReportService {
    private final DataRepository<Patient> patientRepo;
    private final DataRepository<Appointment> appointmentRepo;
    private final DataRepository<QueueEntry> queueRepo;
    private final DataRepository<Consultation> consultationRepo;
    private final DataRepository<Invoice> invoiceRepo;
    private final PharmacyService pharmacyService;
    private final ActivityLogService activityLogService;

    public ReportService(DataRepository<Patient> patientRepo,
                         DataRepository<Appointment> appointmentRepo,
                         DataRepository<QueueEntry> queueRepo,
                         DataRepository<Consultation> consultationRepo,
                         DataRepository<Invoice> invoiceRepo,
                         PharmacyService pharmacyService,
                         ActivityLogService activityLogService) {
        this.patientRepo = Objects.requireNonNull(patientRepo, "patientRepo must not be null");
        this.appointmentRepo = Objects.requireNonNull(appointmentRepo, "appointmentRepo must not be null");
        this.queueRepo = Objects.requireNonNull(queueRepo, "queueRepo must not be null");
        this.consultationRepo = Objects.requireNonNull(consultationRepo, "consultationRepo must not be null");
        this.invoiceRepo = Objects.requireNonNull(invoiceRepo, "invoiceRepo must not be null");
        this.pharmacyService = Objects.requireNonNull(pharmacyService, "pharmacyService must not be null");
        this.activityLogService = Objects.requireNonNull(activityLogService, "activityLogService must not be null");
    }

    /** Revenue = money actually received: payments whose paidAt is inside [start, end], both days included. */
    public double getTotalRevenueBetween(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new InvalidOperationException("Start and end dates are required.");
        }
        if (start.isAfter(end)) {
            throw new InvalidOperationException("Start date cannot be after end date.");
        }

        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = end.plusDays(1).atStartOfDay();

        double total = 0.0;
        for (Invoice invoice : invoiceRepo.findAll()) {
            if (invoice.getPayments() == null) {
                continue;
            }
            for (Payment payment : invoice.getPayments()) {
                LocalDateTime paidAt = payment.getPaidAt();
                if (paidAt != null && !paidAt.isBefore(from) && paidAt.isBefore(to)) {
                    total += payment.getAmount();
                }
            }
        }
        return total;
    }

    /** Appointment counts for one day: TOTAL plus one entry per status (zero when none). */
    public Map<String, Long> getAppointmentStatsForDate(LocalDate date) {
        if (date == null) {
            throw new InvalidOperationException("Date is required.");
        }

        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("TOTAL", 0L);
        for (AppointmentStatus status : AppointmentStatus.values()) {
            stats.put(status.name(), 0L);
        }

        for (Appointment appointment : appointmentRepo.findAll()) {
            if (!date.equals(appointment.getDate())) {
                continue;
            }
            stats.merge("TOTAL", 1L, Long::sum);
            if (appointment.getStatus() != null) {
                stats.merge(appointment.getStatus().name(), 1L, Long::sum);
            }
        }
        return stats;
    }

    /** All registered patients. */
    public long getTotalPatients() {
        return patientRepo.findAll().size();
    }

    /** Patients currently waiting in the queue. */
    public long getWaitingPatientsCount() {
        long count = 0;
        for (QueueEntry entry : queueRepo.findAll()) {
            if (entry.getStatus() == QueueStatus.WAITING) {
                count++;
            }
        }
        return count;
    }

    /** Consultations carried out on the given day. */
    public long getCompletedConsultationsCount(LocalDate date) {
        if (date == null) {
            throw new InvalidOperationException("Date is required.");
        }
        long count = 0;
        for (Consultation consultation : consultationRepo.findAll()) {
            LocalDateTime when = consultation.getConsultationDate();
            if (when != null && when.toLocalDate().equals(date)) {
                count++;
            }
        }
        return count;
    }

    /** Medicines at or below their reorder level (including out of stock). */
    public List<Medication> getLowStockMedications() {
        return pharmacyService.getLowStockMedications();
    }

    /** Latest activity entries, newest first. */
    public List<ActivityLog> getRecentActivities(int limit) {
        return activityLogService.getRecentActivities(limit);
    }

    /** Daily payment revenue across [start, end] inclusive, keyed by date in chronological order. */
    public Map<LocalDate, Double> getDailyRevenueBetween(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new InvalidOperationException("Start and end dates are required.");
        }
        if (start.isAfter(end)) {
            throw new InvalidOperationException("Start date cannot be after end date.");
        }

        Map<LocalDate, Double> daily = new LinkedHashMap<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            daily.put(day, 0.0);
        }

        for (Invoice invoice : invoiceRepo.findAll()) {
            if (invoice.getPayments() == null) {
                continue;
            }
            for (Payment payment : invoice.getPayments()) {
                LocalDateTime paidAt = payment.getPaidAt();
                if (paidAt == null) {
                    continue;
                }
                LocalDate paidDate = paidAt.toLocalDate();
                if (!paidDate.isBefore(start) && !paidDate.isAfter(end)) {
                    daily.merge(paidDate, payment.getAmount(), Double::sum);
                }
            }
        }
        return daily;
    }

    /** Total unpaid remaining balance across all invoices. */
    public double getTotalOutstandingBalance() {
        double total = 0.0;
        for (Invoice invoice : invoiceRepo.findAll()) {
            total += invoice.getRemainingBalance();
        }
        return total;
    }

    /** Counts of invoices grouped by status. */
    public Map<InvoiceStatus, Long> getInvoiceStatusCounts() {
        Map<InvoiceStatus, Long> counts = new LinkedHashMap<>();
        for (InvoiceStatus status : InvoiceStatus.values()) {
            counts.put(status, 0L);
        }
        for (Invoice invoice : invoiceRepo.findAll()) {
            if (invoice.getStatus() != null) {
                counts.merge(invoice.getStatus(), 1L, Long::sum);
            }
        }
        return counts;
    }

    /** Appointment counts grouped by department ID. */
    public Map<String, Long> getAppointmentCountsByDepartmentId() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Appointment appointment : appointmentRepo.findAll()) {
            if (appointment.getDepartmentId() != null && !appointment.getDepartmentId().isBlank()) {
                counts.merge(appointment.getDepartmentId(), 1L, Long::sum);
            }
        }
        return counts;
    }
}
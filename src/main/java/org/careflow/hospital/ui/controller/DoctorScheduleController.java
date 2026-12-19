package org.careflow.hospital.ui.controller;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.model.QueueStatus;
import org.careflow.hospital.model.User;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Controller for the Doctor's daily schedule and live active queue view.
 * Resolves the logged-in doctor profile safely, supports starting or resuming consultations,
 * and auto-refreshes via a view-scoped {@link HospitalEventListener}.
 */
public class DoctorScheduleController {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("EEE, yyyy-MM-dd");

    @FXML private VBox missingProfilePane;
    @FXML private Label missingProfileMessageLabel;
    @FXML private VBox mainContentPane;

    @FXML private Label statusBannerLabel;
    @FXML private Label doctorNameLabel;
    @FXML private Label doctorMetaLabel;
    @FXML private DatePicker datePicker;
    @FXML private Button todayButton;
    @FXML private Button refreshButton;

    @FXML private Label scheduledCountLabel;
    @FXML private Label waitingCountLabel;
    @FXML private Label inProgressCountLabel;
    @FXML private Label completedCountLabel;

    @FXML private Label appointmentCountLabel;
    @FXML private Label scheduleDateLabel;
    @FXML private TableView<Appointment> appointmentsTable;
    @FXML private TableColumn<Appointment, String> aptTimeCol;
    @FXML private TableColumn<Appointment, String> aptPatientCol;
    @FXML private TableColumn<Appointment, AppointmentStatus> aptStatusCol;
    @FXML private TableColumn<Appointment, String> aptNotesCol;
    @FXML private TableColumn<Appointment, Appointment> aptActionCol;

    @FXML private Label queueCountLabel;
    @FXML private TableView<QueueEntry> queueTable;
    @FXML private TableColumn<QueueEntry, String> queueTokenCol;
    @FXML private TableColumn<QueueEntry, String> queuePatientCol;
    @FXML private TableColumn<QueueEntry, PriorityLevel> queuePriorityCol;
    @FXML private TableColumn<QueueEntry, QueueStatus> queueStatusCol;

    private MainLayoutController mainLayout;
    private HospitalFacade facade;
    private DisplayLookup displayLookup;
    private Doctor currentDoctor;

    private Map<String, String> patientNameMap = new HashMap<>();
    private Map<String, QueueEntry> queueByAppointmentId = new HashMap<>();
    private final HospitalEventListener eventListener = this::onHospitalEvent;

    @FXML
    private void initialize() {
        UiDialogs.clearBanner(statusBannerLabel);
        configureAppointmentsTable();
        configureQueueTable();

        datePicker.setValue(LocalDate.now());
        datePicker.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (currentDoctor != null && newVal != null) {
                refreshData();
            }
        });
    }

    public void init(MainLayoutController mainLayout) {
        init(mainLayout, null);
    }

    public void init(MainLayoutController mainLayout, String successMessage) {
        this.mainLayout = Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        this.displayLookup = mainLayout.getDisplayLookup();

        User currentUser = mainLayout.getCurrentUser();
        try {
            this.currentDoctor = facade.getDoctorService().getDoctorByUserId(currentUser.getId());
        } catch (InvalidOperationException e) {
            showMissingDoctorProfile(currentUser);
            return;
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Doctor Profile", e);
            showMissingDoctorProfile(currentUser);
            return;
        }

        missingProfilePane.setVisible(false);
        missingProfilePane.setManaged(false);
        mainContentPane.setVisible(true);
        mainContentPane.setManaged(true);

        String deptName = displayLookup.departmentName(currentDoctor.getDepartmentId());
        doctorNameLabel.setText(safeText(currentDoctor.getFullName()));
        doctorMetaLabel.setText(safeText(currentDoctor.getSpecialty())
                + "   •   " + deptName
                + "   •   Fee: " + formatCurrency(currentDoctor.getConsultationFee()));

        if (successMessage != null && !successMessage.isBlank()) {
            UiDialogs.showSuccessBanner(statusBannerLabel, successMessage);
        }

        refreshData();
        mainLayout.registerViewListener(eventListener);
    }

    private void showMissingDoctorProfile(User user) {
        this.currentDoctor = null;
        mainContentPane.setVisible(false);
        mainContentPane.setManaged(false);
        missingProfilePane.setVisible(true);
        missingProfilePane.setManaged(true);

        String username = user != null ? safeText(user.getUsername()) : "this user";
        missingProfileMessageLabel.setText(
                "No Doctor profile is linked to account \"" + username + "\". "
                        + "Please contact an administrator to link your user account to a Doctor record "
                        + "before viewing schedules or starting consultations."
        );
    }

    private void onHospitalEvent(HospitalEvent event) {
        if (event == null || event.getType() == null || currentDoctor == null) {
            return;
        }
        EventType type = event.getType();
        if (type == EventType.QUEUE_UPDATED
                || type == EventType.PATIENT_CALLED
                || type == EventType.APPOINTMENT_BOOKED
                || type == EventType.APPOINTMENT_UPDATED
                || type == EventType.CONSULTATION_COMPLETED) {
            Platform.runLater(this::refreshData);
        }
    }

    @FXML
    private void handleToday() {
        datePicker.setValue(LocalDate.now());
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        refreshData();
    }

    private void refreshData() {
        if (facade == null || currentDoctor == null) {
            return;
        }
        LocalDate selectedDate = datePicker.getValue() != null ? datePicker.getValue() : LocalDate.now();
        try {
            this.patientNameMap = displayLookup != null ? displayLookup.patientNameMap() : Map.of();

            List<Appointment> appointments = new ArrayList<>(
                    facade.getAppointmentService().getDoctorSchedule(currentDoctor.getId(), selectedDate)
            );
            appointments.sort(Comparator.comparing(Appointment::getTimeSlot, Comparator.nullsLast(Comparator.naturalOrder())));

            List<QueueEntry> activeQueue = new ArrayList<>(
                    facade.getQueueService().getActiveDoctorQueue(currentDoctor.getId())
            );
            this.queueByAppointmentId = new HashMap<>();
            for (QueueEntry entry : activeQueue) {
                if (entry != null && entry.getAppointmentId() != null) {
                    queueByAppointmentId.put(entry.getAppointmentId(), entry);
                }
            }

            String selectedAptId = appointmentsTable.getSelectionModel().getSelectedItem() != null
                    ? appointmentsTable.getSelectionModel().getSelectedItem().getId()
                    : null;

            appointmentsTable.setItems(FXCollections.observableArrayList(appointments));
            if (selectedAptId != null) {
                appointments.stream()
                        .filter(a -> selectedAptId.equals(a.getId()))
                        .findFirst()
                        .ifPresent(a -> appointmentsTable.getSelectionModel().select(a));
            }
            appointmentsTable.refresh();

            String selectedQueueId = queueTable.getSelectionModel().getSelectedItem() != null
                    ? queueTable.getSelectionModel().getSelectedItem().getId()
                    : null;

            queueTable.setItems(FXCollections.observableArrayList(activeQueue));
            if (selectedQueueId != null) {
                activeQueue.stream()
                        .filter(q -> selectedQueueId.equals(q.getId()))
                        .findFirst()
                        .ifPresent(q -> queueTable.getSelectionModel().select(q));
            }
            queueTable.refresh();

            // Update counts & labels
            scheduleDateLabel.setText(selectedDate.format(DATE_FORMAT));
            appointmentCountLabel.setText(appointments.size()
                    + (appointments.size() == 1 ? " appointment" : " appointments"));
            queueCountLabel.setText(activeQueue.size() + " active");

            long inProgress = appointments.stream()
                    .filter(a -> a.getStatus() == AppointmentStatus.IN_PROGRESS).count();
            long completed = appointments.stream()
                    .filter(a -> a.getStatus() == AppointmentStatus.COMPLETED).count();
            long waiting = activeQueue.stream()
                    .filter(q -> q.getStatus() == QueueStatus.WAITING || q.getStatus() == QueueStatus.CALLED).count();

            scheduledCountLabel.setText(String.valueOf(appointments.size()));
            waitingCountLabel.setText(String.valueOf(waiting));
            inProgressCountLabel.setText(String.valueOf(inProgress));
            completedCountLabel.setText(String.valueOf(completed));
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Schedule", e);
        }
    }

    private void handleStartVisit(Appointment appointment) {
        if (facade == null || appointment == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);
        try {
            facade.startConsultation(appointment.getId());
            mainLayout.openDoctorConsultation(appointment.getId());
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Start Visit", e);
            refreshData();
        }
    }

    private void handleOpenConsultation(Appointment appointment) {
        if (mainLayout == null || appointment == null) {
            return;
        }
        mainLayout.openDoctorConsultation(appointment.getId());
    }

    private void configureAppointmentsTable() {
        appointmentsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        appointmentsTable.setPlaceholder(new Label("No appointments scheduled for this date."));

        aptTimeCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().getTimeSlot() != null ? c.getValue().getTimeSlot().format(TIME_FORMAT) : "—"
        ));
        aptPatientCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                lookupPatientName(c.getValue().getPatientId())
        ));
        aptStatusCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getStatus()));
        aptStatusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(AppointmentStatus status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(UiDialogs.createBadge(
                            UiDialogs.formatEnumLabel(status),
                            appointmentStatusBadgeClass(status)
                    ));
                    setText(null);
                }
            }
        });
        aptNotesCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(safeText(c.getValue().getNotes())));

        aptActionCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        aptActionCol.setSortable(false);
        aptActionCol.setCellFactory(col -> new TableCell<>() {
            private final Button startBtn = new Button("Start Visit");
            private final Button openBtn = new Button("Open Consultation");

            {
                startBtn.getStyleClass().setAll("button", "btn-primary", "btn-sm");
                startBtn.setOnAction(e -> {
                    Appointment apt = getItem();
                    if (apt != null) {
                        handleStartVisit(apt);
                    }
                });

                openBtn.getStyleClass().setAll("button", "btn-secondary", "btn-sm");
                openBtn.setOnAction(e -> {
                    Appointment apt = getItem();
                    if (apt != null) {
                        handleOpenConsultation(apt);
                    }
                });
            }

            @Override
            protected void updateItem(Appointment apt, boolean empty) {
                super.updateItem(apt, empty);
                if (empty || apt == null || apt.getStatus() == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                if (apt.getStatus() == AppointmentStatus.CHECKED_IN) {
                    boolean isToday = LocalDate.now().equals(apt.getDate());
                    QueueEntry queueEntry = queueByAppointmentId.get(apt.getId());
                    boolean isCalled = queueEntry != null && queueEntry.getStatus() == QueueStatus.CALLED;
                    startBtn.setDisable(!isToday || !isCalled);
                    if (!isToday) {
                        startBtn.setTooltip(new Tooltip("Only today's appointments can be started"));
                    } else if (!isCalled) {
                        startBtn.setTooltip(new Tooltip("Call patient first"));
                    } else {
                        startBtn.setTooltip(null);
                    }
                    setGraphic(startBtn);
                    setText(null);
                } else if (apt.getStatus() == AppointmentStatus.IN_PROGRESS) {
                    setGraphic(openBtn);
                    setText(null);
                } else {
                    setGraphic(null);
                    setText("—");
                }
            }
        });
    }

    private void configureQueueTable() {
        queueTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        queueTable.setPlaceholder(new Label("No patients currently in your active queue."));

        queueTokenCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(safeText(c.getValue().getToken())));
        queuePatientCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                lookupPatientName(c.getValue().getPatientId())
        ));
        queuePriorityCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getPriority()));
        queuePriorityCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(PriorityLevel priority, boolean empty) {
                super.updateItem(priority, empty);
                if (empty || priority == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(UiDialogs.createBadge(
                            UiDialogs.formatEnumLabel(priority),
                            priorityBadgeClass(priority)
                    ));
                    setText(null);
                }
            }
        });
        queueStatusCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getStatus()));
        queueStatusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(QueueStatus status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(UiDialogs.createBadge(
                            UiDialogs.formatEnumLabel(status),
                            queueStatusBadgeClass(status)
                    ));
                    setText(null);
                }
            }
        });
    }

    private String lookupPatientName(String patientId) {
        if (patientId == null || patientId.isBlank()) {
            return "—";
        }
        return patientNameMap.getOrDefault(
                patientId,
                displayLookup != null ? displayLookup.patientName(patientId) : patientId
        );
    }

    private String appointmentStatusBadgeClass(AppointmentStatus status) {
        return switch (status) {
            case BOOKED -> "status-booked";
            case CHECKED_IN -> "status-checked-in";
            case IN_PROGRESS -> "status-in-progress";
            case COMPLETED -> "status-completed";
            case CANCELLED -> "status-cancelled";
            case NO_SHOW -> "status-no-show";
        };
    }

    private String priorityBadgeClass(PriorityLevel priority) {
        return switch (priority) {
            case NORMAL -> "priority-normal";
            case HIGH -> "priority-high";
            case URGENT -> "priority-urgent";
        };
    }

    private String queueStatusBadgeClass(QueueStatus status) {
        return switch (status) {
            case WAITING -> "status-waiting";
            case CALLED -> "status-called";
            case IN_CONSULTATION -> "status-in-consultation";
            case COMPLETED -> "status-completed";
            case NO_SHOW -> "status-no-show";
        };
    }

    private String formatCurrency(double amount) {
        return String.format("$%.2f", amount);
    }

    private String safeText(String value) {
        return (value == null || value.isBlank()) ? "—" : value.trim();
    }

    private Window getWindow() {
        Node node = mainContentPane != null ? mainContentPane : missingProfilePane;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

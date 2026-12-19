package org.careflow.hospital.ui.controller;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.model.QueueStatus;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.service.reception.strategy.AgingPriorityStrategy;
import org.careflow.hospital.service.reception.strategy.FifoQueueStrategy;
import org.careflow.hospital.service.reception.strategy.PriorityQueueStrategy;
import org.careflow.hospital.service.reception.strategy.QueueOrderingStrategy;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Controller for Receptionist Live Queue Management: view active queue by doctor or all,
 * switch queue ordering Strategy (FIFO / Priority / Aging Priority), call next patient,
 * handle no-shows through {@link HospitalFacade}, and auto-refresh via Observer events.
 */
public class ReceptionQueueController {
    private static final DateTimeFormatter CHECKIN_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final String STRATEGY_FIFO = "FIFO";
    private static final String STRATEGY_PRIORITY = "Priority";
    private static final String STRATEGY_AGING = "Aging Priority";

    @FXML private Label nowCallingTokenLabel;
    @FXML private Label nowCallingPatientLabel;
    @FXML private Label nowCallingDetailLabel;
    @FXML private Label nowCallingStatusBadge;
    @FXML private Button noShowCallingButton;

    @FXML private ComboBox<Doctor> doctorFilterCombo;
    @FXML private ComboBox<String> strategyCombo;
    @FXML private Button refreshButton;
    @FXML private Button callNextButton;
    @FXML private Label statusBannerLabel;
    @FXML private Label countLabel;
    @FXML private Label strategyHintLabel;

    @FXML private TableView<QueueEntry> queueTable;
    @FXML private TableColumn<QueueEntry, String> tokenCol;
    @FXML private TableColumn<QueueEntry, String> patientCol;
    @FXML private TableColumn<QueueEntry, String> doctorCol;
    @FXML private TableColumn<QueueEntry, PriorityLevel> priorityCol;
    @FXML private TableColumn<QueueEntry, QueueStatus> statusCol;
    @FXML private TableColumn<QueueEntry, String> checkInTimeCol;
    @FXML private TableColumn<QueueEntry, QueueEntry> actionCol;

    private HospitalFacade facade;
    private DisplayLookup displayLookup;

    private Map<String, String> patientNameMap = new HashMap<>();
    private Map<String, String> doctorNameMap = new HashMap<>();
    private QueueOrderingStrategy activeStrategy = new FifoQueueStrategy();
    private QueueEntry currentCallingEntry;

    private final HospitalEventListener queueEventListener = this::onHospitalEvent;

    @FXML
    private void initialize() {
        UiDialogs.clearBanner(statusBannerLabel);
        configureControls();
        configureTable();
    }

    public void init(MainLayoutController mainLayout) {
        Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        this.displayLookup = mainLayout.getDisplayLookup();

        // Sync initial strategy with QueueService
        facade.getQueueService().setOrderingStrategy(activeStrategy);
        strategyHintLabel.setText("Ordering: " + strategyCombo.getValue());

        populateDoctorFilter();
        refreshQueue();

        mainLayout.registerViewListener(queueEventListener);
    }

    private void onHospitalEvent(HospitalEvent event) {
        if (event == null || event.getType() == null) {
            return;
        }
        EventType type = event.getType();
        if (type == EventType.QUEUE_UPDATED
                || type == EventType.PATIENT_CALLED
                || type == EventType.APPOINTMENT_UPDATED) {
            Platform.runLater(this::refreshQueue);
        }
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        populateDoctorFilter();
        refreshQueue();
    }

    @FXML
    private void handleCallNext() {
        if (facade == null) {
            return;
        }
        Doctor selectedDoctor = doctorFilterCombo.getValue();
        if (selectedDoctor == null) {
            UiDialogs.showWarning(getWindow(), "Select a Doctor",
                    "Please select a specific doctor before calling the next patient.");
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        try {
            QueueEntry called = facade.getQueueService().callNextPatient(selectedDoctor.getId());
            refreshQueue();
            selectEntryById(called.getId());
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    "Now calling token " + safeText(called.getToken())
                            + " — " + lookupPatientName(called.getPatientId())
                            + " for " + lookupDoctorName(called.getDoctorId()) + "."
            );
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Call Next Patient", e);
        }
    }

    @FXML
    private void handleNoShowCalling() {
        if (currentCallingEntry != null) {
            handleMarkNoShow(currentCallingEntry);
        }
    }

    private void handleMarkNoShow(QueueEntry entry) {
        if (facade == null || entry == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        boolean confirmed = UiDialogs.confirmDestructive(
                getWindow(),
                "Mark No-Show",
                "Mark token " + safeText(entry.getToken()) + " as No-Show?",
                "Patient: " + lookupPatientName(entry.getPatientId())
                        + "\nDoctor: " + lookupDoctorName(entry.getDoctorId())
                        + "\n\nThis will mark both the queue entry and the linked appointment as NO_SHOW.",
                "Mark No-Show"
        );
        if (!confirmed) {
            return;
        }

        try {
            facade.markQueueNoShow(entry.getId());
            refreshQueue();
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    "Marked token " + safeText(entry.getToken())
                            + " (" + lookupPatientName(entry.getPatientId()) + ") as No-Show."
            );
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Mark No-Show", e);
        }
    }

    private void applyStrategy(String strategyName) {
        if (strategyName == null) {
            return;
        }
        activeStrategy = switch (strategyName) {
            case STRATEGY_PRIORITY -> new PriorityQueueStrategy();
            case STRATEGY_AGING -> new AgingPriorityStrategy();
            default -> new FifoQueueStrategy();
        };
        if (facade != null) {
            try {
                facade.getQueueService().setOrderingStrategy(activeStrategy);
                strategyHintLabel.setText("Ordering: " + strategyName);
                refreshQueue();
            } catch (RuntimeException e) {
                UiErrorHandler.showError(getWindow(), "Unable to Switch Strategy", e);
            }
        }
    }

    private void populateDoctorFilter() {
        if (facade == null) {
            return;
        }
        Doctor previousDoctor = doctorFilterCombo.getValue();
        String previousDoctorId = previousDoctor != null ? previousDoctor.getId() : null;

        try {
            List<Doctor> options = new ArrayList<>();
            options.add(null);
            List<Doctor> doctors = new ArrayList<>(facade.getDoctorService().getAllDoctors());
            doctors.sort(Comparator.comparing(Doctor::getFullName, Comparator.nullsLast(String::compareToIgnoreCase)));
            options.addAll(doctors);

            doctorFilterCombo.setItems(FXCollections.observableArrayList(options));
            if (previousDoctorId != null) {
                Doctor match = doctors.stream()
                        .filter(d -> previousDoctorId.equals(d.getId()))
                        .findFirst()
                        .orElse(null);
                doctorFilterCombo.setValue(match);
            } else {
                doctorFilterCombo.setValue(null);
            }
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Doctors", e);
        }
    }

    private void refreshQueue() {
        if (facade == null) {
            return;
        }
        try {
            this.patientNameMap = displayLookup != null ? displayLookup.patientNameMap() : Map.of();
            this.doctorNameMap = displayLookup != null ? displayLookup.doctorNameMap() : Map.of();

            Doctor selectedDoctor = doctorFilterCombo.getValue();
            List<QueueEntry> activeEntries;
            if (selectedDoctor != null) {
                activeEntries = new ArrayList<>(facade.getQueueService().getActiveDoctorQueue(selectedDoctor.getId()));
                callNextButton.setDisable(false);
                callNextButton.setTooltip(new Tooltip("Call next waiting patient for " + safeText(selectedDoctor.getFullName())));
            } else {
                List<QueueEntry> allEntries = facade.getQueueService().getAllQueueEntries();
                activeEntries = new ArrayList<>();
                allEntries.stream()
                        .filter(e -> e.getStatus() == QueueStatus.IN_CONSULTATION
                                || e.getStatus() == QueueStatus.CALLED)
                        .forEach(activeEntries::add);
                List<QueueEntry> waiting = allEntries.stream()
                        .filter(e -> e.getStatus() == QueueStatus.WAITING)
                        .toList();
                activeEntries.addAll(activeStrategy.sortQueue(waiting));
                callNextButton.setDisable(true);
                callNextButton.setTooltip(new Tooltip("Select a specific doctor to call the next patient."));
            }

            QueueEntry previousSelection = queueTable.getSelectionModel().getSelectedItem();
            String previousSelectedId = previousSelection != null ? previousSelection.getId() : null;

            queueTable.setItems(FXCollections.observableArrayList(activeEntries));
            if (previousSelectedId != null) {
                activeEntries.stream()
                        .filter(entry -> previousSelectedId.equals(entry.getId()))
                        .findFirst()
                        .ifPresent(entry -> queueTable.getSelectionModel().select(entry));
            }
            queueTable.refresh();

            long waitingCount = activeEntries.stream().filter(e -> e.getStatus() == QueueStatus.WAITING).count();
            countLabel.setText(activeEntries.size()
                    + (activeEntries.size() == 1 ? " active entry" : " active entries")
                    + " (" + waitingCount + " waiting)");

            updateNowCallingCard(activeEntries);
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Live Queue", e);
        }
    }

    private void updateNowCallingCard(List<QueueEntry> activeEntries) {
        currentCallingEntry = activeEntries.stream()
                .filter(entry -> entry.getStatus() == QueueStatus.CALLED)
                .findFirst()
                .orElse(null);

        if (currentCallingEntry != null) {
            nowCallingTokenLabel.setText(safeText(currentCallingEntry.getToken()));
            nowCallingPatientLabel.setText(lookupPatientName(currentCallingEntry.getPatientId()));
            nowCallingDetailLabel.setText("Doctor: " + lookupDoctorName(currentCallingEntry.getDoctorId())
                    + "   •   Priority: " + UiDialogs.formatEnumLabel(currentCallingEntry.getPriority())
                    + "   •   Checked in: " + formatCheckInTime(currentCallingEntry));
            nowCallingStatusBadge.setText("Called");
            nowCallingStatusBadge.getStyleClass().setAll("badge", "status-called");
            noShowCallingButton.setDisable(false);
            return;
        }

        QueueEntry inConsultation = activeEntries.stream()
                .filter(entry -> entry.getStatus() == QueueStatus.IN_CONSULTATION)
                .findFirst()
                .orElse(null);
        if (inConsultation != null) {
            nowCallingTokenLabel.setText(safeText(inConsultation.getToken()));
            nowCallingPatientLabel.setText(lookupPatientName(inConsultation.getPatientId()));
            nowCallingDetailLabel.setText("Doctor: " + lookupDoctorName(inConsultation.getDoctorId())
                    + "   •   Currently in consultation");
            nowCallingStatusBadge.setText("In Consultation");
            nowCallingStatusBadge.getStyleClass().setAll("badge", "status-in-consultation");
            noShowCallingButton.setDisable(true);
            return;
        }

        nowCallingTokenLabel.setText("—");
        nowCallingPatientLabel.setText("No patient currently being called");
        Doctor selectedDoctor = doctorFilterCombo.getValue();
        nowCallingDetailLabel.setText(selectedDoctor != null
                ? "Click \"Call Next Patient\" to call the next waiting patient for " + safeText(selectedDoctor.getFullName()) + "."
                : "Select a specific doctor above to call the next waiting patient.");
        nowCallingStatusBadge.setText("Idle");
        nowCallingStatusBadge.getStyleClass().setAll("badge", "badge-muted");
        noShowCallingButton.setDisable(true);
    }

    private void selectEntryById(String entryId) {
        if (entryId == null) {
            return;
        }
        queueTable.getItems().stream()
                .filter(entry -> entryId.equals(entry.getId()))
                .findFirst()
                .ifPresent(entry -> queueTable.getSelectionModel().select(entry));
    }

    private void configureControls() {
        doctorFilterCombo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Doctor item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(item == null ? "All Doctors" : formatDoctorOption(item));
                }
            }
        });
        doctorFilterCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Doctor item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(item == null ? "All Doctors" : formatDoctorOption(item));
                }
            }
        });
        doctorFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (facade != null) {
                refreshQueue();
            }
        });

        strategyCombo.setItems(FXCollections.observableArrayList(
                STRATEGY_FIFO, STRATEGY_PRIORITY, STRATEGY_AGING
        ));
        strategyCombo.setValue(STRATEGY_FIFO);
        strategyCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && !newVal.equals(oldVal)) {
                applyStrategy(newVal);
            }
        });
    }

    private void configureTable() {
        queueTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        queueTable.setPlaceholder(new Label("No active patients in the queue."));

        tokenCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getToken())));
        patientCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(lookupPatientName(cellData.getValue().getPatientId())));
        doctorCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(lookupDoctorName(cellData.getValue().getDoctorId())));

        priorityCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getPriority()));
        priorityCol.setCellFactory(col -> new TableCell<>() {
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

        statusCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getStatus()));
        statusCol.setCellFactory(col -> new TableCell<>() {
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

        checkInTimeCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(formatCheckInTime(cellData.getValue())));

        actionCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue()));
        actionCol.setSortable(false);
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button noShowBtn = new Button("No-Show");

            {
                noShowBtn.getStyleClass().setAll("button", "btn-danger-outline", "btn-sm");
                noShowBtn.setOnAction(event -> {
                    QueueEntry entry = getItem();
                    if (entry != null) {
                        handleMarkNoShow(entry);
                    }
                });
            }

            @Override
            protected void updateItem(QueueEntry entry, boolean empty) {
                super.updateItem(entry, empty);
                if (empty || entry == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    noShowBtn.setDisable(entry.getStatus() != QueueStatus.CALLED);
                    setGraphic(noShowBtn);
                    setText(null);
                }
            }
        });
    }

    private String formatDoctorOption(Doctor doctor) {
        String name = safeText(doctor.getFullName());
        if (doctor.getSpecialty() != null && !doctor.getSpecialty().isBlank()) {
            return name + " — " + doctor.getSpecialty().trim();
        }
        return name;
    }

    private String formatCheckInTime(QueueEntry entry) {
        if (entry == null || entry.getCheckInTime() == null) {
            return "—";
        }
        return entry.getCheckInTime().format(CHECKIN_TIME_FORMAT);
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

    private String lookupDoctorName(String doctorId) {
        if (doctorId == null || doctorId.isBlank()) {
            return "—";
        }
        return doctorNameMap.getOrDefault(
                doctorId,
                displayLookup != null ? displayLookup.doctorName(doctorId) : doctorId
        );
    }

    private String priorityBadgeClass(PriorityLevel priority) {
        if (priority == null) {
            return "badge-muted";
        }
        return switch (priority) {
            case NORMAL -> "priority-normal";
            case HIGH -> "priority-high";
            case URGENT -> "priority-urgent";
        };
    }

    private String queueStatusBadgeClass(QueueStatus status) {
        if (status == null) {
            return "badge-muted";
        }
        return switch (status) {
            case WAITING -> "status-waiting";
            case CALLED -> "status-called";
            case IN_CONSULTATION -> "status-in-consultation";
            case COMPLETED -> "status-completed";
            case NO_SHOW -> "status-no-show";
        };
    }

    private String safeText(String text) {
        return (text == null || text.isBlank()) ? "—" : text.trim();
    }

    private Window getWindow() {
        Node node = queueTable != null ? queueTable : callNextButton;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

package org.careflow.hospital.ui.controller;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.model.PriorityLevel;
import org.careflow.hospital.model.QueueEntry;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Controller for Receptionist Appointment Management: filter schedule, book with dynamic
 * available slots, check in with priority, reschedule, and cancel through {@link HospitalFacade}.
 */
public class ReceptionAppointmentsController {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    @FXML private DatePicker dateFilterPicker;
    @FXML private Button todayButton;
    @FXML private Button allDatesButton;
    @FXML private ComboBox<Doctor> doctorFilterCombo;
    @FXML private ComboBox<AppointmentStatus> statusFilterCombo;
    @FXML private Button refreshButton;
    @FXML private Button bookAppointmentButton;
    @FXML private Label statusBannerLabel;
    @FXML private Label countLabel;

    @FXML private TableView<Appointment> appointmentsTable;
    @FXML private TableColumn<Appointment, String> idCol;
    @FXML private TableColumn<Appointment, String> patientCol;
    @FXML private TableColumn<Appointment, String> doctorCol;
    @FXML private TableColumn<Appointment, String> departmentCol;
    @FXML private TableColumn<Appointment, String> dateTimeCol;
    @FXML private TableColumn<Appointment, AppointmentStatus> statusCol;
    @FXML private TableColumn<Appointment, Appointment> actionsCol;

    private HospitalFacade facade;
    private DisplayLookup displayLookup;

    private List<Appointment> allAppointments = new ArrayList<>();
    private Map<String, String> patientNameMap = new HashMap<>();
    private Map<String, String> doctorNameMap = new HashMap<>();
    private Map<String, String> departmentNameMap = new HashMap<>();

    @FXML
    private void initialize() {
        UiDialogs.clearBanner(statusBannerLabel);
        configureFilters();
        configureTable();
    }

    public void init(MainLayoutController mainLayout) {
        Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        this.displayLookup = mainLayout.getDisplayLookup();
        populateDoctorFilter();
        refreshAppointments();
    }

    @FXML
    private void handleToday() {
        dateFilterPicker.setValue(LocalDate.now());
    }

    @FXML
    private void handleAllDates() {
        dateFilterPicker.setValue(null);
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        populateDoctorFilter();
        refreshAppointments();
    }

    @FXML
    private void handleBookAppointment() {
        if (facade == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        List<Patient> activePatients;
        List<Doctor> activeDoctors;
        try {
            activePatients = facade.getPatientService().getAllPatients().stream()
                    .filter(Patient::isActive)
                    .sorted(Comparator.comparing(Patient::getFullName, Comparator.nullsLast(String::compareToIgnoreCase)))
                    .toList();
            activeDoctors = facade.getDoctorService().getAllDoctors().stream()
                    .filter(Doctor::isActive)
                    .sorted(Comparator.comparing(Doctor::getFullName, Comparator.nullsLast(String::compareToIgnoreCase)))
                    .toList();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Prepare Booking Form", e);
            return;
        }

        if (activePatients.isEmpty()) {
            UiDialogs.showWarning(getWindow(), "No Active Patients",
                    "Please register at least one active patient before booking an appointment.");
            return;
        }
        if (activeDoctors.isEmpty()) {
            UiDialogs.showWarning(getWindow(), "No Active Doctors",
                    "There are no active doctors available for booking.");
            return;
        }

        Dialog<Appointment> dialog = new Dialog<>();
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.setTitle("Book Appointment");
        dialog.setHeaderText("Schedule a new appointment within doctor shift hours");
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        ButtonType bookBtnType = new ButtonType("Book Appointment", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, bookBtnType);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setMaxWidth(Double.MAX_VALUE);
        UiDialogs.clearBanner(errorBanner);

        ComboBox<Patient> patientCombo = new ComboBox<>(FXCollections.observableArrayList(activePatients));
        patientCombo.setMaxWidth(Double.MAX_VALUE);
        patientCombo.setPromptText("Select patient");
        configurePatientCombo(patientCombo);

        ComboBox<Doctor> doctorCombo = new ComboBox<>(FXCollections.observableArrayList(activeDoctors));
        doctorCombo.setMaxWidth(Double.MAX_VALUE);
        doctorCombo.setPromptText("Select doctor");
        configureDoctorCombo(doctorCombo, false);
        Doctor preselectedDoctor = doctorFilterCombo.getValue();
        if (preselectedDoctor != null && preselectedDoctor.isActive()) {
            doctorCombo.setValue(preselectedDoctor);
        } else {
            doctorCombo.setValue(activeDoctors.get(0));
        }

        DatePicker datePicker = new DatePicker(
                dateFilterPicker.getValue() != null && !dateFilterPicker.getValue().isBefore(LocalDate.now())
                        ? dateFilterPicker.getValue()
                        : LocalDate.now()
        );
        datePicker.setMaxWidth(Double.MAX_VALUE);

        ComboBox<LocalTime> slotCombo = new ComboBox<>();
        slotCombo.setMaxWidth(Double.MAX_VALUE);
        slotCombo.setPromptText("Select available time slot");
        configureTimeSlotCombo(slotCombo);

        Label slotHintLabel = new Label();
        slotHintLabel.getStyleClass().add("muted-text");
        slotHintLabel.setWrapText(true);

        TextArea notesArea = new TextArea();
        notesArea.setPromptText("Reason for visit or reception notes (optional)");
        notesArea.setPrefRowCount(2);
        notesArea.setWrapText(true);

        Runnable reloadSlots = () -> populateAvailableSlots(
                doctorCombo.getValue() != null ? doctorCombo.getValue().getId() : null,
                datePicker.getValue(),
                slotCombo,
                slotHintLabel,
                errorBanner
        );
        doctorCombo.valueProperty().addListener((obs, oldVal, newVal) -> reloadSlots.run());
        datePicker.valueProperty().addListener((obs, oldVal, newVal) -> reloadSlots.run());
        reloadSlots.run();

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(8, 4, 4, 4));
        grid.setPrefWidth(460);

        addFormRow(grid, 0, "Patient *", patientCombo);
        addFormRow(grid, 1, "Doctor *", doctorCombo);
        addFormRow(grid, 2, "Date *", datePicker);
        addFormRow(grid, 3, "Time Slot *", slotCombo);
        grid.add(slotHintLabel, 1, 4);
        addFormRow(grid, 5, "Notes", notesArea);

        VBox content = new VBox(12, errorBanner, grid);
        content.setPadding(new Insets(10, 12, 6, 12));
        dialog.getDialogPane().setContent(content);

        Node bookButton = dialog.getDialogPane().lookupButton(bookBtnType);
        if (bookButton instanceof Button btn) {
            btn.getStyleClass().add("btn-primary");
        }
        Node cancelButton = dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (cancelButton instanceof Button btn) {
            btn.getStyleClass().add("btn-secondary");
        }

        final Appointment[] bookedHolder = new Appointment[1];
        bookButton.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            UiDialogs.markFieldError(patientCombo, false);
            UiDialogs.markFieldError(doctorCombo, false);
            UiDialogs.markFieldError(datePicker, false);
            UiDialogs.markFieldError(slotCombo, false);

            if (patientCombo.getValue() == null) {
                UiDialogs.markFieldError(patientCombo, true);
                UiDialogs.showErrorBanner(errorBanner, "Please select a patient.");
                event.consume();
                return;
            }
            if (doctorCombo.getValue() == null) {
                UiDialogs.markFieldError(doctorCombo, true);
                UiDialogs.showErrorBanner(errorBanner, "Please select a doctor.");
                event.consume();
                return;
            }
            if (datePicker.getValue() == null) {
                UiDialogs.markFieldError(datePicker, true);
                UiDialogs.showErrorBanner(errorBanner, "Please select an appointment date.");
                event.consume();
                return;
            }
            if (slotCombo.getValue() == null) {
                UiDialogs.markFieldError(slotCombo, true);
                UiDialogs.showErrorBanner(errorBanner, "Please select an available time slot.");
                event.consume();
                return;
            }

            try {
                bookedHolder[0] = facade.getAppointmentService().bookAppointment(
                        patientCombo.getValue().getId(),
                        doctorCombo.getValue().getId(),
                        datePicker.getValue(),
                        slotCombo.getValue(),
                        notesArea.getText() == null ? "" : notesArea.getText().trim()
                );
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                reloadSlots.run();
                event.consume();
            }
        });

        dialog.setResultConverter(buttonType -> buttonType == bookBtnType ? bookedHolder[0] : null);

        Optional<Appointment> result = dialog.showAndWait();
        if (result.isPresent() && result.get() != null) {
            Appointment booked = result.get();
            if (dateFilterPicker.getValue() != null && !dateFilterPicker.getValue().equals(booked.getDate())) {
                dateFilterPicker.setValue(booked.getDate());
            }
            refreshAppointments();
            selectAppointmentById(booked.getId());
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    "Booked appointment " + booked.getId() + " for "
                            + lookupPatientName(booked.getPatientId()) + " with "
                            + lookupDoctorName(booked.getDoctorId()) + " on "
                            + formatDateTime(booked) + "."
            );
        }
    }

    private void handleCheckIn(Appointment appointment) {
        if (facade == null || appointment == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        Dialog<PriorityLevel> dialog = new Dialog<>();
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.setTitle("Check In Patient");
        dialog.setHeaderText("Check in " + lookupPatientName(appointment.getPatientId())
                + " for " + lookupDoctorName(appointment.getDoctorId()));
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        ButtonType confirmType = new ButtonType("Check In & Issue Token", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, confirmType);

        ComboBox<PriorityLevel> priorityCombo = new ComboBox<>(
                FXCollections.observableArrayList(PriorityLevel.values())
        );
        priorityCombo.setValue(PriorityLevel.NORMAL);
        priorityCombo.setMaxWidth(Double.MAX_VALUE);
        priorityCombo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(PriorityLevel item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : UiDialogs.formatEnumLabel(item));
            }
        });
        priorityCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(PriorityLevel item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : UiDialogs.formatEnumLabel(item));
            }
        });

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(8, 4, 4, 4));
        grid.setPrefWidth(380);
        addFormRow(grid, 0, "Appointment", new Label(appointment.getId() + " (" + formatDateTime(appointment) + ")"));
        addFormRow(grid, 1, "Priority Level *", priorityCombo);

        dialog.getDialogPane().setContent(grid);

        Node confirmBtn = dialog.getDialogPane().lookupButton(confirmType);
        if (confirmBtn instanceof Button btn) {
            btn.getStyleClass().add("btn-primary");
        }
        Node cancelBtn = dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (cancelBtn instanceof Button btn) {
            btn.getStyleClass().add("btn-secondary");
        }

        dialog.setResultConverter(btnType -> btnType == confirmType ? priorityCombo.getValue() : null);

        Optional<PriorityLevel> result = dialog.showAndWait();
        if (result.isPresent() && result.get() != null) {
            PriorityLevel priority = result.get();
            try {
                QueueEntry entry = facade.checkInAppointment(appointment.getId(), priority);
                refreshAppointments();
                UiDialogs.showSuccessBanner(
                        statusBannerLabel,
                        "Checked in " + lookupPatientName(appointment.getPatientId())
                                + " with token " + entry.getToken()
                                + " (" + UiDialogs.formatEnumLabel(priority) + " priority)."
                );
            } catch (RuntimeException e) {
                UiErrorHandler.showError(getWindow(), "Check-In Failed", e);
            }
        }
    }

    private void handleReschedule(Appointment appointment) {
        if (facade == null || appointment == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        Dialog<Boolean> dialog = new Dialog<>();
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.setTitle("Reschedule Appointment");
        dialog.setHeaderText("Reschedule " + appointment.getId() + " — "
                + lookupPatientName(appointment.getPatientId())
                + " with " + lookupDoctorName(appointment.getDoctorId()));
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        ButtonType saveBtnType = new ButtonType("Reschedule", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, saveBtnType);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setMaxWidth(Double.MAX_VALUE);
        UiDialogs.clearBanner(errorBanner);

        DatePicker newDatePicker = new DatePicker(
                appointment.getDate() != null && !appointment.getDate().isBefore(LocalDate.now())
                        ? appointment.getDate()
                        : LocalDate.now()
        );
        newDatePicker.setMaxWidth(Double.MAX_VALUE);

        ComboBox<LocalTime> newSlotCombo = new ComboBox<>();
        newSlotCombo.setMaxWidth(Double.MAX_VALUE);
        newSlotCombo.setPromptText("Select new available slot");
        configureTimeSlotCombo(newSlotCombo);

        Label slotHintLabel = new Label();
        slotHintLabel.getStyleClass().add("muted-text");
        slotHintLabel.setWrapText(true);

        Runnable reloadSlots = () -> populateAvailableSlots(
                appointment.getDoctorId(),
                newDatePicker.getValue(),
                newSlotCombo,
                slotHintLabel,
                errorBanner
        );
        newDatePicker.valueProperty().addListener((obs, oldVal, newVal) -> reloadSlots.run());
        reloadSlots.run();

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(8, 4, 4, 4));
        grid.setPrefWidth(420);
        addFormRow(grid, 0, "Current Slot", new Label(formatDateTime(appointment)));
        addFormRow(grid, 1, "New Date *", newDatePicker);
        addFormRow(grid, 2, "New Time Slot *", newSlotCombo);
        grid.add(slotHintLabel, 1, 3);

        VBox content = new VBox(12, errorBanner, grid);
        content.setPadding(new Insets(10, 12, 6, 12));
        dialog.getDialogPane().setContent(content);

        Node saveBtn = dialog.getDialogPane().lookupButton(saveBtnType);
        if (saveBtn instanceof Button btn) {
            btn.getStyleClass().add("btn-primary");
        }
        Node cancelBtn = dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (cancelBtn instanceof Button btn) {
            btn.getStyleClass().add("btn-secondary");
        }

        final boolean[] rescheduled = {false};
        saveBtn.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            UiDialogs.markFieldError(newDatePicker, false);
            UiDialogs.markFieldError(newSlotCombo, false);

            if (newDatePicker.getValue() == null) {
                UiDialogs.markFieldError(newDatePicker, true);
                UiDialogs.showErrorBanner(errorBanner, "Please select a new date.");
                event.consume();
                return;
            }
            if (newSlotCombo.getValue() == null) {
                UiDialogs.markFieldError(newSlotCombo, true);
                UiDialogs.showErrorBanner(errorBanner, "Please select an available time slot.");
                event.consume();
                return;
            }

            try {
                facade.getAppointmentService().rescheduleAppointment(
                        appointment.getId(),
                        newDatePicker.getValue(),
                        newSlotCombo.getValue()
                );
                rescheduled[0] = true;
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                reloadSlots.run();
                event.consume();
            }
        });

        dialog.setResultConverter(btnType -> btnType == saveBtnType && rescheduled[0]);
        Optional<Boolean> result = dialog.showAndWait();
        if (result.isPresent() && result.get()) {
            refreshAppointments();
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    "Rescheduled appointment " + appointment.getId() + " to " + formatDateTime(appointment) + "."
            );
        }
    }

    private void handleCancel(Appointment appointment) {
        if (facade == null || appointment == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        String message = "Cancel appointment " + appointment.getId()
                + " for " + lookupPatientName(appointment.getPatientId())
                + " (" + formatDateTime(appointment) + ")?";
        if (appointment.getStatus() == AppointmentStatus.CHECKED_IN) {
            message += "\n\nThis patient is already checked in. Cancelling will also remove their active queue entry.";
        }

        boolean confirmed = UiDialogs.confirmDestructive(
                getWindow(),
                "Cancel Appointment",
                "Confirm Appointment Cancellation",
                message,
                "Cancel Appointment"
        );
        if (!confirmed) {
            return;
        }

        try {
            facade.cancelAppointment(appointment.getId());
            refreshAppointments();
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    "Cancelled appointment " + appointment.getId()
                            + " for " + lookupPatientName(appointment.getPatientId()) + "."
            );
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Cancel Appointment", e);
        }
    }

    private void populateAvailableSlots(String doctorId,
                                        LocalDate date,
                                        ComboBox<LocalTime> slotCombo,
                                        Label hintLabel,
                                        Label errorBanner) {
        slotCombo.getItems().clear();
        slotCombo.setValue(null);

        if (doctorId == null || doctorId.isBlank() || date == null) {
            slotCombo.setDisable(true);
            hintLabel.setText("Select a doctor and date to load available slots.");
            return;
        }
        try {
            List<LocalTime> slots = facade.getAppointmentService().getAvailableSlots(doctorId, date);
            if (slots.isEmpty()) {
                slotCombo.setDisable(true);
                hintLabel.setText("No available slots for this doctor on " + date.format(DATE_FORMAT) + ".");
            } else {
                slotCombo.setDisable(false);
                slotCombo.setItems(FXCollections.observableArrayList(slots));
                slotCombo.setValue(slots.get(0));
                hintLabel.setText(slots.size() + (slots.size() == 1 ? " slot" : " slots") + " available.");
            }
        } catch (RuntimeException ex) {
            slotCombo.setDisable(true);
            hintLabel.setText("Unable to load available slots.");
            UiErrorHandler.showInlineError(errorBanner, ex);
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

    private void refreshAppointments() {
        if (facade == null) {
            return;
        }
        try {
            this.patientNameMap = displayLookup != null ? displayLookup.patientNameMap() : Map.of();
            this.doctorNameMap = displayLookup != null ? displayLookup.doctorNameMap() : Map.of();
            this.departmentNameMap = displayLookup != null ? displayLookup.departmentNameMap() : Map.of();

            List<Appointment> fetched = new ArrayList<>(facade.getAppointmentService().getAllAppointments());
            fetched.sort(Comparator
                    .comparing(Appointment::getDate, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(Appointment::getTimeSlot, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(Appointment::getId, Comparator.nullsLast(String::compareToIgnoreCase)));
            this.allAppointments = fetched;
            applyFilters();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Appointments", e);
        }
    }

    private void applyFilters() {
        LocalDate selectedDate = dateFilterPicker.getValue();
        Doctor selectedDoctor = doctorFilterCombo.getValue();
        AppointmentStatus selectedStatus = statusFilterCombo.getValue();

        List<Appointment> filtered = allAppointments.stream()
                .filter(apt -> {
                    if (selectedDate != null && !selectedDate.equals(apt.getDate())) {
                        return false;
                    }
                    if (selectedDoctor != null && !Objects.equals(selectedDoctor.getId(), apt.getDoctorId())) {
                        return false;
                    }
                    if (selectedStatus != null && apt.getStatus() != selectedStatus) {
                        return false;
                    }
                    return true;
                })
                .toList();

        Appointment previousSelection = appointmentsTable.getSelectionModel().getSelectedItem();
        String previousSelectedId = previousSelection != null ? previousSelection.getId() : null;

        appointmentsTable.setItems(FXCollections.observableArrayList(filtered));
        if (previousSelectedId != null) {
            filtered.stream()
                    .filter(a -> previousSelectedId.equals(a.getId()))
                    .findFirst()
                    .ifPresent(a -> appointmentsTable.getSelectionModel().select(a));
        }
        appointmentsTable.refresh();

        countLabel.setText("Showing " + filtered.size()
                + (filtered.size() == 1 ? " appointment" : " appointments")
                + (selectedDate != null ? " on " + selectedDate.format(DATE_FORMAT) : " (all dates)"));
    }

    private void selectAppointmentById(String appointmentId) {
        if (appointmentId == null) {
            return;
        }
        appointmentsTable.getItems().stream()
                .filter(a -> appointmentId.equals(a.getId()))
                .findFirst()
                .ifPresent(a -> appointmentsTable.getSelectionModel().select(a));
    }

    private void configureFilters() {
        dateFilterPicker.setValue(LocalDate.now());
        configureDoctorCombo(doctorFilterCombo, true);

        List<AppointmentStatus> statuses = new ArrayList<>();
        statuses.add(null);
        statuses.addAll(List.of(AppointmentStatus.values()));
        statusFilterCombo.setItems(FXCollections.observableArrayList(statuses));
        statusFilterCombo.setValue(null);
        statusFilterCombo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(AppointmentStatus item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(item == null ? "All Statuses" : UiDialogs.formatEnumLabel(item));
                }
            }
        });
        statusFilterCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(AppointmentStatus item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(item == null ? "All Statuses" : UiDialogs.formatEnumLabel(item));
                }
            }
        });

        dateFilterPicker.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        doctorFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        statusFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
    }

    private void configureTable() {
        appointmentsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        appointmentsTable.setPlaceholder(new Label("No appointments match the selected filters."));

        idCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getId())));
        patientCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(lookupPatientName(cellData.getValue().getPatientId())));
        doctorCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(lookupDoctorName(cellData.getValue().getDoctorId())));
        departmentCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(lookupDepartmentName(cellData.getValue().getDepartmentId())));
        dateTimeCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(formatDateTime(cellData.getValue())));

        statusCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getStatus()));
        statusCol.setCellFactory(col -> new TableCell<>() {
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

        actionsCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue()));
        actionsCol.setSortable(false);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button checkInBtn = new Button("Check In");
            private final Button rescheduleBtn = new Button("Reschedule");
            private final Button cancelBtn = new Button("Cancel");
            private final HBox box = new HBox(6, checkInBtn, rescheduleBtn, cancelBtn);

            {
                box.setAlignment(Pos.CENTER_LEFT);
                checkInBtn.getStyleClass().setAll("button", "btn-primary", "btn-sm");
                rescheduleBtn.getStyleClass().setAll("button", "btn-secondary", "btn-sm");
                cancelBtn.getStyleClass().setAll("button", "btn-danger-outline", "btn-sm");

                checkInBtn.setOnAction(event -> {
                    Appointment apt = getItem();
                    if (apt != null) {
                        handleCheckIn(apt);
                    }
                });
                rescheduleBtn.setOnAction(event -> {
                    Appointment apt = getItem();
                    if (apt != null) {
                        handleReschedule(apt);
                    }
                });
                cancelBtn.setOnAction(event -> {
                    Appointment apt = getItem();
                    if (apt != null) {
                        handleCancel(apt);
                    }
                });
            }

            @Override
            protected void updateItem(Appointment apt, boolean empty) {
                super.updateItem(apt, empty);
                if (empty || apt == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    AppointmentStatus status = apt.getStatus();
                    boolean isBooked = status == AppointmentStatus.BOOKED;
                    boolean canCancel = status == AppointmentStatus.BOOKED
                            || status == AppointmentStatus.CHECKED_IN;

                    checkInBtn.setDisable(!isBooked);
                    rescheduleBtn.setDisable(!isBooked);
                    cancelBtn.setDisable(!canCancel);

                    setGraphic(box);
                    setText(null);
                }
            }
        });
    }

    private void configurePatientCombo(ComboBox<Patient> combo) {
        combo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Patient item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatPatientOption(item));
            }
        });
        combo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Patient item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "Select patient" : formatPatientOption(item));
            }
        });
    }

    private void configureDoctorCombo(ComboBox<Doctor> combo, boolean includeAllOption) {
        combo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Doctor item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else if (item == null) {
                    setText(includeAllOption ? "All Doctors" : "");
                } else {
                    setText(formatDoctorOption(item));
                }
            }
        });
        combo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Doctor item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else if (item == null) {
                    setText(includeAllOption ? "All Doctors" : "Select doctor");
                } else {
                    setText(formatDoctorOption(item));
                }
            }
        });
    }

    private void configureTimeSlotCombo(ComboBox<LocalTime> combo) {
        combo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(LocalTime item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.format(TIME_FORMAT));
            }
        });
        combo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(LocalTime item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "No slot selected" : item.format(TIME_FORMAT));
            }
        });
    }

    private String formatPatientOption(Patient patient) {
        return safeText(patient.getFullName()) + " (" + safeText(patient.getId()) + ")";
    }

    private String formatDoctorOption(Doctor doctor) {
        String name = safeText(doctor.getFullName());
        if (doctor.getSpecialty() != null && !doctor.getSpecialty().isBlank()) {
            return name + " — " + doctor.getSpecialty().trim();
        }
        return name;
    }

    private String formatDateTime(Appointment apt) {
        if (apt == null) {
            return "—";
        }
        String date = apt.getDate() != null ? apt.getDate().format(DATE_FORMAT) : "—";
        String time = apt.getTimeSlot() != null ? apt.getTimeSlot().format(TIME_FORMAT) : "—";
        return date + "  " + time;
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

    private String lookupDepartmentName(String departmentId) {
        if (departmentId == null || departmentId.isBlank()) {
            return "—";
        }
        return departmentNameMap.getOrDefault(
                departmentId,
                displayLookup != null ? displayLookup.departmentName(departmentId) : departmentId
        );
    }

    private String appointmentStatusBadgeClass(AppointmentStatus status) {
        if (status == null) {
            return "badge-muted";
        }
        return switch (status) {
            case BOOKED -> "status-booked";
            case CHECKED_IN -> "status-checked-in";
            case IN_PROGRESS -> "status-in-progress";
            case COMPLETED -> "status-completed";
            case CANCELLED -> "status-cancelled";
            case NO_SHOW -> "status-no-show";
        };
    }

    private void addFormRow(GridPane grid, int row, String labelText, Node field) {
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");
        label.setMinWidth(115);
        GridPane.setHgrow(field, Priority.ALWAYS);
        grid.add(label, 0, row);
        grid.add(field, 1, row);
    }

    private String safeText(String text) {
        return (text == null || text.isBlank()) ? "—" : text.trim();
    }

    private Window getWindow() {
        Node node = appointmentsTable != null ? appointmentsTable : bookAppointmentButton;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

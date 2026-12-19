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
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class AdminDoctorsController {
    private static final String STATUS_ALL = "All Statuses";
    private static final String STATUS_ACTIVE = "Active";
    private static final String STATUS_INACTIVE = "Inactive";
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FLEX_TIME_FMT = DateTimeFormatter.ofPattern("H:mm");

    @FXML
    private TextField searchField;
    @FXML
    private ComboBox<Department> departmentFilterCombo;
    @FXML
    private ComboBox<String> statusFilterCombo;
    @FXML
    private Button refreshButton;
    @FXML
    private Button addDoctorButton;
    @FXML
    private Label statusBannerLabel;
    @FXML
    private Label countLabel;
    @FXML
    private Button editSelectedButton;
    @FXML
    private Button toggleSelectedButton;
    @FXML
    private Button deleteSelectedButton;

    @FXML
    private TableView<Doctor> doctorsTable;
    @FXML
    private TableColumn<Doctor, String> fullNameCol;
    @FXML
    private TableColumn<Doctor, String> specialtyCol;
    @FXML
    private TableColumn<Doctor, String> departmentCol;
    @FXML
    private TableColumn<Doctor, String> feeCol;
    @FXML
    private TableColumn<Doctor, String> workingDaysCol;
    @FXML
    private TableColumn<Doctor, String> hoursCol;
    @FXML
    private TableColumn<Doctor, String> slotCol;
    @FXML
    private TableColumn<Doctor, Boolean> statusCol;
    @FXML
    private TableColumn<Doctor, Doctor> actionsCol;

    private MainLayoutController mainLayout;
    private HospitalFacade facade;
    private DisplayLookup displayLookup;

    private List<Doctor> allDoctors = new ArrayList<>();
    private List<Department> allDepartments = new ArrayList<>();
    private Map<String, String> doctorNameMap = new HashMap<>();
    private Map<String, String> departmentNameMap = new HashMap<>();

    @FXML
    private void initialize() {
        UiDialogs.clearBanner(statusBannerLabel);
        configureFilters();
        configureTable();
    }

    public void init(MainLayoutController mainLayout) {
        this.mainLayout = Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        this.displayLookup = mainLayout.getDisplayLookup();
        refreshData();
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        refreshData();
    }

    @FXML
    private void handleAddDoctor() {
        if (facade == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        List<Department> departments;
        try {
            departments = facade.getDepartmentService().getAllDepartments();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Departments", e);
            return;
        }

        if (departments.isEmpty()) {
            UiDialogs.showWarning(
                    getWindow(),
                    "No Departments Available",
                    "Please create at least one hospital department before onboarding a doctor.");
            return;
        }

        Dialog<Doctor> dialog = new Dialog<>();
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.setTitle("Add Doctor & Account");
        dialog.setHeaderText("Create a doctor profile with a linked CareFlow login account");
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        ButtonType createBtnType = new ButtonType("Create Doctor", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, createBtnType);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setMaxWidth(Double.MAX_VALUE);
        UiDialogs.clearBanner(errorBanner);

        // Account & Personal fields
        TextField fullNameField = new TextField();
        fullNameField.setPromptText("e.g. Dr. Omar Hassan");
        TextField phoneField = new TextField();
        phoneField.setPromptText("e.g. 01012345678");
        TextField usernameField = new TextField();
        usernameField.setPromptText("e.g. dr.omar");
        TextField passwordField = new TextField();
        passwordField.setPromptText("Plain-text password");

        // Clinical profile fields
        TextField specialtyField = new TextField();
        specialtyField.setPromptText("e.g. Interventional Cardiology");
        ComboBox<Department> departmentCombo = createDepartmentCombo(departments, false);
        departmentCombo.setValue(departments.get(0));
        TextField feeField = new TextField("100.00");
        feeField.setPromptText("e.g. 150.00");

        // Schedule fields
        Map<DayOfWeek, CheckBox> dayChecks = createWorkingDayCheckboxes(EnumSet.of(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY));
        FlowPane daysPane = createDaysFlowPane(dayChecks);

        ComboBox<String> startTimeCombo = createTimeCombo("09:00");
        ComboBox<String> endTimeCombo = createTimeCombo("17:00");
        Spinner<Integer> slotSpinner = createSlotDurationSpinner(30);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPrefWidth(560);

        addSectionHeader(grid, 0, "Login Account & Contact");
        addTwoColumnRow(grid, 1, "Full Name *", fullNameField, "Phone *", phoneField);
        addTwoColumnRow(grid, 2, "Username *", usernameField, "Password *", passwordField);

        addSectionHeader(grid, 3, "Clinical Profile");
        addTwoColumnRow(grid, 4, "Specialty *", specialtyField, "Department *", departmentCombo);
        addTwoColumnRow(grid, 5, "Consultation Fee ($)", feeField, "Slot Duration (min)", slotSpinner);

        addSectionHeader(grid, 6, "Working Schedule");
        addTwoColumnRow(grid, 7, "Shift Start (HH:mm) *", startTimeCombo, "Shift End (HH:mm) *", endTimeCombo);

        Label daysLabel = new Label("Working Days *");
        daysLabel.getStyleClass().add("field-label");
        grid.add(daysLabel, 0, 8, 4, 1);
        grid.add(daysPane, 0, 9, 4, 1);

        VBox content = new VBox(12, errorBanner, grid);
        content.setPadding(new Insets(10, 14, 6, 14));
        dialog.getDialogPane().setContent(content);

        styleDialogButtons(dialog, createBtnType);

        final Doctor[] createdHolder = new Doctor[1];
        Node createButton = dialog.getDialogPane().lookupButton(createBtnType);
        createButton.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            clearFieldErrors(fullNameField, phoneField, usernameField, passwordField,
                    specialtyField, departmentCombo, feeField, startTimeCombo, endTimeCombo, slotSpinner);

            if (!UiDialogs.validateRequiredField(fullNameField, "Full Name", errorBanner)
                    || !UiDialogs.validateRequiredField(phoneField, "Phone", errorBanner)
                    || !UiDialogs.validateRequiredField(usernameField, "Username", errorBanner)
                    || !UiDialogs.validateRequiredField(passwordField, "Password", errorBanner)
                    || !UiDialogs.validateRequiredField(specialtyField, "Specialty", errorBanner)) {
                event.consume();
                return;
            }

            Department selectedDept = departmentCombo.getValue();
            if (selectedDept == null) {
                UiDialogs.markFieldError(departmentCombo, true);
                UiDialogs.showErrorBanner(errorBanner, "Department is required.");
                event.consume();
                return;
            }

            Double fee = parseFee(feeField, errorBanner);
            LocalTime shiftStart = parseTime(startTimeCombo, "Shift Start", errorBanner);
            LocalTime shiftEnd = parseTime(endTimeCombo, "Shift End", errorBanner);
            Integer slotMinutes = readSpinnerValue(slotSpinner, errorBanner);
            Set<DayOfWeek> workingDays = collectSelectedDays(dayChecks);

            if (fee == null || shiftStart == null || shiftEnd == null || slotMinutes == null) {
                event.consume();
                return;
            }
            if (workingDays.isEmpty()) {
                UiDialogs.showErrorBanner(errorBanner, "Select at least one working day.");
                event.consume();
                return;
            }

            try {
                User doctorUser = new User(
                        null,
                        usernameField.getText().trim(),
                        passwordField.getText(),
                        fullNameField.getText().trim(),
                        Role.DOCTOR);
                Doctor doctorProfile = new Doctor(
                        null,
                        null,
                        fullNameField.getText().trim(),
                        phoneField.getText().trim(),
                        selectedDept.getId(),
                        specialtyField.getText().trim(),
                        workingDays,
                        shiftStart,
                        shiftEnd,
                        slotMinutes,
                        fee);
                createdHolder[0] = facade.createDoctorWithAccount(doctorUser, doctorProfile);
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                event.consume();
            }
        });

        dialog.setResultConverter(buttonType -> buttonType == createBtnType ? createdHolder[0] : null);

        Optional<Doctor> result = dialog.showAndWait();
        if (result.isPresent() && result.get() != null) {
            Doctor created = result.get();
            refreshData();
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    "Onboarded " + created.getFullName() + " (" + created.getId()
                            + ") in " + displayLookup.departmentName(created.getDepartmentId()) + ".");
        }
    }

    @FXML
    private void handleEditSelected() {
        Doctor selected = doctorsTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            openEditDoctorDialog(selected);
        }
    }

    @FXML
    private void handleToggleSelected() {
        Doctor selected = doctorsTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            toggleDoctorStatus(selected);
        }
    }

    @FXML
    private void handleDeleteSelected() {
        Doctor selected = doctorsTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            deleteDoctor(selected);
        }
    }

    private void openEditDoctorDialog(Doctor existing) {
        if (facade == null || existing == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        List<Department> departments;
        try {
            departments = facade.getDepartmentService().getAllDepartments();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Departments", e);
            return;
        }

        Dialog<Doctor> dialog = new Dialog<>();
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.setTitle("Edit Doctor Schedule & Fee");
        String linkedUserLabel = displayLookup != null ? displayLookup.userName(existing.getUserId())
                : safeText(existing.getUserId());
        dialog.setHeaderText("Update " + safeText(existing.getFullName())
                + " (" + safeText(existing.getId()) + " • Account: " + linkedUserLabel + ")");
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        ButtonType saveBtnType = new ButtonType("Save Changes", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, saveBtnType);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setMaxWidth(Double.MAX_VALUE);
        UiDialogs.clearBanner(errorBanner);

        TextField fullNameField = new TextField(safeEmpty(existing.getFullName()));
        TextField phoneField = new TextField(safeEmpty(existing.getPhone()));
        TextField specialtyField = new TextField(safeEmpty(existing.getSpecialty()));

        ComboBox<Department> departmentCombo = createDepartmentCombo(departments, false);
        departments.stream()
                .filter(d -> Objects.equals(d.getId(), existing.getDepartmentId()))
                .findFirst()
                .ifPresent(departmentCombo::setValue);

        TextField feeField = new TextField(String.format(Locale.US, "%.2f", existing.getConsultationFee()));

        Set<DayOfWeek> currentDays = existing.getWorkingDays() != null
                ? existing.getWorkingDays()
                : EnumSet.noneOf(DayOfWeek.class);
        Map<DayOfWeek, CheckBox> dayChecks = createWorkingDayCheckboxes(currentDays);
        FlowPane daysPane = createDaysFlowPane(dayChecks);

        ComboBox<String> startTimeCombo = createTimeCombo(
                existing.getShiftStart() != null ? existing.getShiftStart().format(TIME_FMT) : "09:00");
        ComboBox<String> endTimeCombo = createTimeCombo(
                existing.getShiftEnd() != null ? existing.getShiftEnd().format(TIME_FMT) : "17:00");
        Spinner<Integer> slotSpinner = createSlotDurationSpinner(
                existing.getSlotDurationMinutes() > 0 ? existing.getSlotDurationMinutes() : 30);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPrefWidth(560);

        addSectionHeader(grid, 0, "Doctor Profile & Fee");
        addTwoColumnRow(grid, 1, "Full Name *", fullNameField, "Phone *", phoneField);
        addTwoColumnRow(grid, 2, "Specialty *", specialtyField, "Department *", departmentCombo);
        addTwoColumnRow(grid, 3, "Consultation Fee ($)", feeField, "Slot Duration (min)", slotSpinner);

        addSectionHeader(grid, 4, "Working Schedule");
        addTwoColumnRow(grid, 5, "Shift Start (HH:mm) *", startTimeCombo, "Shift End (HH:mm) *", endTimeCombo);

        Label daysLabel = new Label("Working Days *");
        daysLabel.getStyleClass().add("field-label");
        grid.add(daysLabel, 0, 6, 4, 1);
        grid.add(daysPane, 0, 7, 4, 1);

        VBox content = new VBox(12, errorBanner, grid);
        content.setPadding(new Insets(10, 14, 6, 14));
        dialog.getDialogPane().setContent(content);

        styleDialogButtons(dialog, saveBtnType);

        final Doctor[] updatedHolder = new Doctor[1];
        Node saveButton = dialog.getDialogPane().lookupButton(saveBtnType);
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            clearFieldErrors(fullNameField, phoneField, specialtyField, departmentCombo,
                    feeField, startTimeCombo, endTimeCombo, slotSpinner);

            if (!UiDialogs.validateRequiredField(fullNameField, "Full Name", errorBanner)
                    || !UiDialogs.validateRequiredField(phoneField, "Phone", errorBanner)
                    || !UiDialogs.validateRequiredField(specialtyField, "Specialty", errorBanner)) {
                event.consume();
                return;
            }

            Department selectedDept = departmentCombo.getValue();
            if (selectedDept == null) {
                UiDialogs.markFieldError(departmentCombo, true);
                UiDialogs.showErrorBanner(errorBanner, "Department is required.");
                event.consume();
                return;
            }

            Double fee = parseFee(feeField, errorBanner);
            LocalTime shiftStart = parseTime(startTimeCombo, "Shift Start", errorBanner);
            LocalTime shiftEnd = parseTime(endTimeCombo, "Shift End", errorBanner);
            Integer slotMinutes = readSpinnerValue(slotSpinner, errorBanner);
            Set<DayOfWeek> workingDays = collectSelectedDays(dayChecks);

            if (fee == null || shiftStart == null || shiftEnd == null || slotMinutes == null) {
                event.consume();
                return;
            }
            if (workingDays.isEmpty()) {
                UiDialogs.showErrorBanner(errorBanner, "Select at least one working day.");
                event.consume();
                return;
            }

            try {
                Doctor updatedCopy = new Doctor(
                        existing.getId(),
                        existing.getUserId(),
                        fullNameField.getText().trim(),
                        phoneField.getText().trim(),
                        selectedDept.getId(),
                        specialtyField.getText().trim(),
                        workingDays,
                        shiftStart,
                        shiftEnd,
                        slotMinutes,
                        fee);
                updatedCopy.setActive(existing.isActive());
                facade.getDoctorService().updateDoctor(updatedCopy);
                updatedHolder[0] = updatedCopy;
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                event.consume();
            }
        });

        dialog.setResultConverter(buttonType -> buttonType == saveBtnType ? updatedHolder[0] : null);

        Optional<Doctor> result = dialog.showAndWait();
        if (result.isPresent() && result.get() != null) {
            Doctor saved = result.get();
            refreshData();
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    "Updated schedule and fee for " + saved.getFullName() + " (" + saved.getId() + ").");
        }
    }

    private void toggleDoctorStatus(Doctor doctor) {
        if (facade == null || doctor == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        boolean currentlyActive = doctor.isActive();
        String name = doctorNameMap.getOrDefault(
                doctor.getId(),
                displayLookup != null ? displayLookup.doctorName(doctor.getId()) : safeText(doctor.getFullName()));

        if (currentlyActive) {
            boolean confirmed = UiDialogs.confirmDestructive(
                    getWindow(),
                    "Deactivate Doctor",
                    "Deactivate " + name + "?",
                    "Deactivated doctors will no longer appear for new appointment bookings until reactivated.",
                    "Deactivate");
            if (!confirmed) {
                return;
            }
        }

        try {
            if (currentlyActive) {
                facade.getDoctorService().deactivateDoctor(doctor.getId());
                UiDialogs.showSuccessBanner(statusBannerLabel, "Deactivated doctor " + name + ".");
            } else {
                facade.getDoctorService().activateDoctor(doctor.getId());
                UiDialogs.showSuccessBanner(statusBannerLabel, "Activated doctor " + name + ".");
            }
            refreshData();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(),
                    currentlyActive ? "Unable to Deactivate Doctor" : "Unable to Activate Doctor", e);
        }
    }

    private void refreshData() {
        if (facade == null) {
            return;
        }
        try {
            List<Doctor> fetchedDoctors = new ArrayList<>(facade.getDoctorService().getAllDoctors());
            fetchedDoctors.sort(Comparator.comparing(Doctor::getId, Comparator.nullsLast(String::compareToIgnoreCase)));
            this.allDoctors = fetchedDoctors;

            List<Department> fetchedDepartments = new ArrayList<>(facade.getDepartmentService().getAllDepartments());
            fetchedDepartments
                    .sort(Comparator.comparing(Department::getName, Comparator.nullsLast(String::compareToIgnoreCase)));
            this.allDepartments = fetchedDepartments;

            this.doctorNameMap = displayLookup != null ? displayLookup.doctorNameMap() : Map.of();
            this.departmentNameMap = displayLookup != null ? displayLookup.departmentNameMap() : Map.of();

            refreshDepartmentFilterOptions();
            applyFilters();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Doctors", e);
        }
    }

    private void refreshDepartmentFilterOptions() {
        Department previous = departmentFilterCombo.getValue();
        String previousId = previous != null ? previous.getId() : null;

        List<Department> options = new ArrayList<>();
        options.add(null);
        options.addAll(allDepartments);
        departmentFilterCombo.setItems(FXCollections.observableArrayList(options));

        if (previousId != null) {
            Department match = allDepartments.stream()
                    .filter(d -> previousId.equals(d.getId()))
                    .findFirst()
                    .orElse(null);
            departmentFilterCombo.setValue(match);
        } else {
            departmentFilterCombo.setValue(null);
        }
    }

    private void applyFilters() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        Department selectedDept = departmentFilterCombo.getValue();
        String selectedStatus = statusFilterCombo.getValue();

        List<Doctor> filtered = allDoctors.stream()
                .filter(doc -> {
                    if (selectedDept != null && !Objects.equals(selectedDept.getId(), doc.getDepartmentId())) {
                        return false;
                    }
                    if (STATUS_ACTIVE.equals(selectedStatus) && !doc.isActive()) {
                        return false;
                    }
                    if (STATUS_INACTIVE.equals(selectedStatus) && doc.isActive()) {
                        return false;
                    }
                    if (query.isEmpty()) {
                        return true;
                    }
                    String deptName = departmentNameMap.getOrDefault(doc.getDepartmentId(), "");
                    return containsIgnoreCase(doc.getId(), query)
                            || containsIgnoreCase(doc.getFullName(), query)
                            || containsIgnoreCase(doc.getSpecialty(), query)
                            || containsIgnoreCase(doc.getPhone(), query)
                            || containsIgnoreCase(deptName, query);
                })
                .toList();

        Doctor previousSelection = doctorsTable.getSelectionModel().getSelectedItem();
        String previousSelectedId = previousSelection != null ? previousSelection.getId() : null;

        doctorsTable.setItems(FXCollections.observableArrayList(filtered));
        if (previousSelectedId != null) {
            filtered.stream()
                    .filter(d -> previousSelectedId.equals(d.getId()))
                    .findFirst()
                    .ifPresent(d -> doctorsTable.getSelectionModel().select(d));
        }
        doctorsTable.refresh();

        countLabel.setText("Showing " + filtered.size() + " of " + allDoctors.size()
                + (allDoctors.size() == 1 ? " doctor" : " doctors"));
        updateSelectionButtons(doctorsTable.getSelectionModel().getSelectedItem());
    }

    private void configureFilters() {
        configureDepartmentComboCells(departmentFilterCombo, true);

        statusFilterCombo.setItems(FXCollections.observableArrayList(STATUS_ALL, STATUS_ACTIVE, STATUS_INACTIVE));
        statusFilterCombo.setValue(STATUS_ALL);

        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        departmentFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        statusFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
    }

    private void configureTable() {
        doctorsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        doctorsTable.setPlaceholder(new Label("No doctors match the current filters."));

        fullNameCol.setCellValueFactory(cellData -> {
            Doctor doc = cellData.getValue();
            String name = doctorNameMap.getOrDefault(
                    doc.getId(),
                    displayLookup != null ? displayLookup.doctorName(doc.getId()) : safeText(doc.getFullName()));
            return new ReadOnlyStringWrapper(name);
        });

        specialtyCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                safeText(cellData.getValue().getSpecialty())));

        departmentCol.setCellValueFactory(cellData -> {
            String deptId = cellData.getValue().getDepartmentId();
            String deptName = departmentNameMap.getOrDefault(
                    deptId,
                    displayLookup != null ? displayLookup.departmentName(deptId) : safeText(deptId));
            return new ReadOnlyStringWrapper(deptName);
        });

        feeCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                String.format(Locale.US, "$%,.2f", cellData.getValue().getConsultationFee())));

        workingDaysCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                formatWorkingDays(cellData.getValue().getWorkingDays())));

        hoursCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                formatWorkingHours(cellData.getValue().getShiftStart(), cellData.getValue().getShiftEnd())));

        slotCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                cellData.getValue().getSlotDurationMinutes() + " min"));

        statusCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().isActive()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Boolean active, boolean empty) {
                super.updateItem(active, empty);
                if (empty || active == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(UiDialogs.createBadge(
                            active ? "Active" : "Inactive",
                            active ? "status-active" : "status-inactive"));
                    setText(null);
                }
            }
        });

        actionsCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue()));
        actionsCol.setSortable(false);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = new Button("Edit");
            private final Button toggleBtn = new Button();
            private final Button deleteBtn = new Button("Delete");
            private final HBox box = new HBox(6, editBtn, toggleBtn, deleteBtn);

            {
                box.setAlignment(Pos.CENTER_LEFT);
                editBtn.getStyleClass().addAll("btn-secondary", "btn-sm");
                deleteBtn.getStyleClass().addAll("btn-danger-outline", "btn-sm");
                editBtn.setOnAction(event -> {
                    Doctor item = getItem();
                    if (item != null) {
                        openEditDoctorDialog(item);
                    }
                });
                toggleBtn.setOnAction(event -> {
                    Doctor item = getItem();
                    if (item != null) {
                        toggleDoctorStatus(item);
                    }
                });
                deleteBtn.setOnAction(event -> {
                    Doctor item = getItem();
                    if (item != null) {
                        deleteDoctor(item);
                    }
                });
            }

            @Override
            protected void updateItem(Doctor doctor, boolean empty) {
                super.updateItem(doctor, empty);
                if (empty || doctor == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    if (doctor.isActive()) {
                        toggleBtn.setText("Deactivate");
                        toggleBtn.getStyleClass().setAll("button", "btn-danger-outline", "btn-sm");
                    } else {
                        toggleBtn.setText("Activate");
                        toggleBtn.getStyleClass().setAll("button", "btn-secondary", "btn-sm");
                    }
                    setGraphic(box);
                    setText(null);
                }
            }
        });

        doctorsTable.setRowFactory(tv -> {
            TableRow<Doctor> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openEditDoctorDialog(row.getItem());
                }
            });
            return row;
        });

        doctorsTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, newVal) -> updateSelectionButtons(newVal));
    }

    private void deleteDoctor(Doctor doctor) {
        if (facade == null || doctor == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        String name = doctorNameMap.getOrDefault(
                doctor.getId(),
                displayLookup != null ? displayLookup.doctorName(doctor.getId()) : safeText(doctor.getFullName()));

        boolean confirmed = UiDialogs.confirmDestructive(
                getWindow(),
                "Delete Doctor",
                "Delete doctor \"" + name + "\"?",
                "This will permanently remove " + name + " (" + doctor.getId()
                        + ") and their linked login account. Doctors with appointments or consultations "
                        + "cannot be deleted — deactivate them instead.",
                "Delete Doctor");
        if (!confirmed) {
            return;
        }

        try {
            facade.deleteDoctor(doctor.getId());
            refreshData();
            UiDialogs.showSuccessBanner(statusBannerLabel, "Deleted doctor " + name + " (" + doctor.getId() + ").");
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Cannot Delete Doctor", e);
        }
    }

    private void updateSelectionButtons(Doctor selected) {
        if (selected == null) {
            editSelectedButton.setDisable(true);
            toggleSelectedButton.setDisable(true);
            deleteSelectedButton.setDisable(true);
            toggleSelectedButton.setText("Deactivate Selected");
            toggleSelectedButton.getStyleClass().setAll("button", "btn-secondary", "btn-sm");
            return;
        }
        editSelectedButton.setDisable(false);
        toggleSelectedButton.setDisable(false);
        deleteSelectedButton.setDisable(false);
        if (selected.isActive()) {
            toggleSelectedButton.setText("Deactivate Selected");
            toggleSelectedButton.getStyleClass().setAll("button", "btn-danger-outline", "btn-sm");
        } else {
            toggleSelectedButton.setText("Activate Selected");
            toggleSelectedButton.getStyleClass().setAll("button", "btn-primary", "btn-sm");
        }
    }

    private ComboBox<Department> createDepartmentCombo(List<Department> departments, boolean includeAll) {
        List<Department> items = new ArrayList<>();
        if (includeAll) {
            items.add(null);
        }
        items.addAll(departments);
        ComboBox<Department> combo = new ComboBox<>(FXCollections.observableArrayList(items));
        combo.setMaxWidth(Double.MAX_VALUE);
        configureDepartmentComboCells(combo, includeAll);
        return combo;
    }

    private void configureDepartmentComboCells(ComboBox<Department> combo, boolean includeAll) {
        combo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Department item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else if (item == null) {
                    setText(includeAll ? "All Departments" : "");
                } else {
                    setText(safeText(item.getName()));
                }
            }
        });
        combo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Department item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else if (item == null) {
                    setText(includeAll ? "All Departments" : "Select department");
                } else {
                    setText(safeText(item.getName()));
                }
            }
        });
    }

    private Map<DayOfWeek, CheckBox> createWorkingDayCheckboxes(Set<DayOfWeek> preselected) {
        Map<DayOfWeek, CheckBox> map = new LinkedHashMap<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            CheckBox cb = new CheckBox(day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
            cb.setSelected(preselected != null && preselected.contains(day));
            map.put(day, cb);
        }
        return map;
    }

    private FlowPane createDaysFlowPane(Map<DayOfWeek, CheckBox> dayChecks) {
        FlowPane pane = new FlowPane(12, 8);
        pane.getChildren().addAll(dayChecks.values());
        return pane;
    }

    private Set<DayOfWeek> collectSelectedDays(Map<DayOfWeek, CheckBox> dayChecks) {
        Set<DayOfWeek> selected = EnumSet.noneOf(DayOfWeek.class);
        for (Map.Entry<DayOfWeek, CheckBox> entry : dayChecks.entrySet()) {
            if (entry.getValue().isSelected()) {
                selected.add(entry.getKey());
            }
        }
        return selected;
    }

    private ComboBox<String> createTimeCombo(String initialValue) {
        List<String> times = new ArrayList<>();
        for (int hour = 6; hour <= 22; hour++) {
            times.add(String.format(Locale.US, "%02d:00", hour));
            times.add(String.format(Locale.US, "%02d:30", hour));
        }
        ComboBox<String> combo = new ComboBox<>(FXCollections.observableArrayList(times));
        combo.setEditable(true);
        combo.setMaxWidth(Double.MAX_VALUE);
        combo.setValue(initialValue);
        combo.getEditor().setText(initialValue);
        return combo;
    }

    private Spinner<Integer> createSlotDurationSpinner(int initialMinutes) {
        Spinner<Integer> spinner = new Spinner<>(5, 240, initialMinutes, 5);
        spinner.setEditable(true);
        spinner.setMaxWidth(Double.MAX_VALUE);
        return spinner;
    }

    private Double parseFee(TextField field, Label errorBanner) {
        String raw = field.getText() == null ? "" : field.getText().trim();
        if (raw.isEmpty()) {
            UiDialogs.markFieldError(field, true);
            UiDialogs.showErrorBanner(errorBanner, "Consultation fee is required.");
            return null;
        }
        try {
            double fee = Double.parseDouble(raw);
            if (Double.isNaN(fee) || Double.isInfinite(fee) || fee < 0) {
                UiDialogs.markFieldError(field, true);
                UiDialogs.showErrorBanner(errorBanner, "Consultation fee must be 0 or greater.");
                return null;
            }
            return fee;
        } catch (NumberFormatException e) {
            UiDialogs.markFieldError(field, true);
            UiDialogs.showErrorBanner(errorBanner, "Consultation fee must be a valid number.");
            return null;
        }
    }

    private LocalTime parseTime(ComboBox<String> combo, String label, Label errorBanner) {
        String raw = combo.getEditor().getText();
        if (raw == null || raw.isBlank()) {
            raw = combo.getValue();
        }
        if (raw == null || raw.isBlank()) {
            UiDialogs.markFieldError(combo, true);
            UiDialogs.showErrorBanner(errorBanner, label + " is required (HH:mm).");
            return null;
        }
        try {
            return LocalTime.parse(raw.trim(), FLEX_TIME_FMT);
        } catch (DateTimeParseException e) {
            UiDialogs.markFieldError(combo, true);
            UiDialogs.showErrorBanner(errorBanner, label + " must use 24-hour HH:mm format (e.g. 09:00).");
            return null;
        }
    }

    private Integer readSpinnerValue(Spinner<Integer> spinner, Label errorBanner) {
        try {
            String raw = spinner.getEditor().getText();
            int value = Integer.parseInt(raw.trim());
            if (value <= 0) {
                UiDialogs.markFieldError(spinner, true);
                UiDialogs.showErrorBanner(errorBanner, "Slot duration must be greater than zero.");
                return null;
            }
            spinner.getValueFactory().setValue(value);
            return value;
        } catch (NumberFormatException e) {
            UiDialogs.markFieldError(spinner, true);
            UiDialogs.showErrorBanner(errorBanner, "Slot duration must be a whole number of minutes.");
            return null;
        }
    }

    private void addSectionHeader(GridPane grid, int row, String title) {
        Label header = new Label(title);
        header.getStyleClass().add("section-title");
        Region spacer = new Region();
        spacer.setPrefHeight(row == 0 ? 0 : 4);
        VBox box = new VBox(2, spacer, header);
        grid.add(box, 0, row, 4, 1);
    }

    private void addTwoColumnRow(GridPane grid, int row,
            String leftLabel, Node leftField,
            String rightLabel, Node rightField) {
        VBox leftBox = new VBox(4);
        Label l1 = new Label(leftLabel);
        l1.getStyleClass().add("field-label");
        leftBox.getChildren().addAll(l1, leftField);
        GridPane.setHgrow(leftBox, Priority.ALWAYS);

        VBox rightBox = new VBox(4);
        Label l2 = new Label(rightLabel);
        l2.getStyleClass().add("field-label");
        rightBox.getChildren().addAll(l2, rightField);
        GridPane.setHgrow(rightBox, Priority.ALWAYS);

        grid.add(leftBox, 0, row, 2, 1);
        grid.add(rightBox, 2, row, 2, 1);
    }

    private void styleDialogButtons(Dialog<?> dialog, ButtonType primaryType) {
        Node primaryBtn = dialog.getDialogPane().lookupButton(primaryType);
        if (primaryBtn instanceof Button btn) {
            btn.getStyleClass().add("btn-primary");
        }
        Node cancelBtn = dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (cancelBtn instanceof Button btn) {
            btn.getStyleClass().add("btn-secondary");
        }
    }

    private void clearFieldErrors(Node... nodes) {
        for (Node node : nodes) {
            UiDialogs.markFieldError(node, false);
        }
    }

    private String formatWorkingDays(Set<DayOfWeek> days) {
        if (days == null || days.isEmpty()) {
            return "—";
        }
        return days.stream()
                .sorted(Comparator.comparingInt(DayOfWeek::getValue))
                .map(d -> d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH))
                .collect(Collectors.joining(", "));
    }

    private String formatWorkingHours(LocalTime start, LocalTime end) {
        if (start == null || end == null) {
            return "—";
        }
        return start.format(TIME_FMT) + " – " + end.format(TIME_FMT);
    }

    private boolean containsIgnoreCase(String value, String queryLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(queryLower);
    }

    private String safeText(String text) {
        return (text == null || text.isBlank()) ? "—" : text.trim();
    }

    private String safeEmpty(String text) {
        return text == null ? "" : text.trim();
    }

    private Window getWindow() {
        Node node = doctorsTable != null ? doctorsTable : addDoctorButton;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

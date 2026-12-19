package org.careflow.hospital.ui.controller;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Controller for Receptionist Patient Management: search, view, register, and edit patient profiles.
 */
public class ReceptionPatientsController {
    private static final DateTimeFormatter DOB_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String STATUS_ALL = "All Statuses";
    private static final String STATUS_ACTIVE = "Active";
    private static final String STATUS_INACTIVE = "Inactive";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilterCombo;
    @FXML private Button refreshButton;
    @FXML private Button registerPatientButton;
    @FXML private Label statusBannerLabel;
    @FXML private Label countLabel;
    @FXML private Button editSelectedButton;

    @FXML private TableView<Patient> patientsTable;
    @FXML private TableColumn<Patient, String> idCol;
    @FXML private TableColumn<Patient, String> fullNameCol;
    @FXML private TableColumn<Patient, String> dobAgeCol;
    @FXML private TableColumn<Patient, String> phoneCol;
    @FXML private TableColumn<Patient, String> allergiesCol;
    @FXML private TableColumn<Patient, String> emergencyCol;
    @FXML private TableColumn<Patient, Boolean> statusCol;
    @FXML private TableColumn<Patient, Patient> actionCol;

    private HospitalFacade facade;
    private List<Patient> allPatients = new ArrayList<>();

    @FXML
    private void initialize() {
        UiDialogs.clearBanner(statusBannerLabel);
        configureFilters();
        configureTable();
    }

    public void init(MainLayoutController mainLayout) {
        Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        refreshPatients();
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        refreshPatients();
    }

    @FXML
    private void handleRegisterPatient() {
        openPatientDialog(null);
    }

    @FXML
    private void handleEditSelected() {
        Patient selected = patientsTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            openPatientDialog(selected);
        }
    }

    private void openPatientDialog(Patient existing) {
        if (facade == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        boolean isEdit = existing != null;
        Dialog<Patient> dialog = new Dialog<>();
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.setTitle(isEdit ? "Edit Patient Profile" : "Register New Patient");
        dialog.setHeaderText(isEdit
                ? "Update details for " + safeText(existing.getFullName()) + " (" + safeText(existing.getId()) + ")"
                : "Enter patient demographic and contact information");
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        ButtonType saveBtnType = new ButtonType(
                isEdit ? "Save Changes" : "Register Patient",
                ButtonBar.ButtonData.OK_DONE
        );
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, saveBtnType);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setMaxWidth(Double.MAX_VALUE);
        UiDialogs.clearBanner(errorBanner);

        TextField fullNameField = new TextField(isEdit ? nullToEmpty(existing.getFullName()) : "");
        fullNameField.setPromptText("e.g. Omar Hassan");

        TextField phoneField = new TextField(isEdit ? nullToEmpty(existing.getPhone()) : "");
        phoneField.setPromptText("e.g. 01012345678");

        DatePicker dobPicker = new DatePicker(isEdit ? existing.getDateOfBirth() : null);
        dobPicker.setPromptText("YYYY-MM-DD (optional)");
        dobPicker.setMaxWidth(Double.MAX_VALUE);

        TextField emergencyField = new TextField(isEdit ? nullToEmpty(existing.getEmergencyContact()) : "");
        emergencyField.setPromptText("Name / phone number");

        TextField addressField = new TextField(isEdit ? nullToEmpty(existing.getAddress()) : "");
        addressField.setPromptText("Street, city");

        TextArea allergiesArea = new TextArea(isEdit ? nullToEmpty(existing.getAllergies()) : "");
        allergiesArea.setPromptText("Known allergies (leave blank if none)");
        allergiesArea.setPrefRowCount(3);
        allergiesArea.setWrapText(true);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(8, 4, 4, 4));
        grid.setPrefWidth(460);

        addFormRow(grid, 0, "Full Name *", fullNameField);
        addFormRow(grid, 1, "Phone *", phoneField);
        addFormRow(grid, 2, "Date of Birth", dobPicker);
        addFormRow(grid, 3, "Emergency Contact", emergencyField);
        addFormRow(grid, 4, "Address", addressField);
        addFormRow(grid, 5, "Allergies", allergiesArea);

        Label note = new Label("Note: Patient ID is auto-generated on registration. Date of birth cannot be in the future.");
        note.getStyleClass().add("muted-text");
        note.setWrapText(true);

        VBox content = new VBox(12, errorBanner, grid, note);
        content.setPadding(new Insets(10, 12, 6, 12));
        dialog.getDialogPane().setContent(content);

        Node saveButton = dialog.getDialogPane().lookupButton(saveBtnType);
        if (saveButton instanceof Button btn) {
            btn.getStyleClass().add("btn-primary");
        }
        Node cancelButton = dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (cancelButton instanceof Button btn) {
            btn.getStyleClass().add("btn-secondary");
        }

        final Patient[] savedHolder = new Patient[1];
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            UiDialogs.markFieldError(fullNameField, false);
            UiDialogs.markFieldError(phoneField, false);
            UiDialogs.markFieldError(dobPicker, false);

            if (!UiDialogs.validateRequiredField(fullNameField, "Full Name", errorBanner)
                    || !UiDialogs.validateRequiredField(phoneField, "Phone", errorBanner)) {
                event.consume();
                return;
            }

            LocalDate dob = dobPicker.getValue();
            if (dob != null && dob.isAfter(LocalDate.now())) {
                UiDialogs.markFieldError(dobPicker, true);
                UiDialogs.showErrorBanner(errorBanner, "Date of birth cannot be in the future.");
                event.consume();
                return;
            }

            try {
                Patient payload = new Patient(
                        isEdit ? existing.getId() : null,
                        fullNameField.getText().trim(),
                        phoneField.getText().trim(),
                        trimToEmpty(addressField.getText()),
                        dob,
                        trimToEmpty(emergencyField.getText()),
                        trimToEmpty(allergiesArea.getText())
                );
                if (isEdit) {
                    payload.setActive(existing.isActive());
                    facade.getPatientService().updatePatient(payload);
                    savedHolder[0] = payload;
                } else {
                    savedHolder[0] = facade.getPatientService().registerPatient(payload);
                }
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                event.consume();
            }
        });

        dialog.setResultConverter(buttonType -> buttonType == saveBtnType ? savedHolder[0] : null);

        Optional<Patient> result = dialog.showAndWait();
        if (result.isPresent() && result.get() != null) {
            Patient saved = result.get();
            refreshPatients();
            selectPatientById(saved.getId());
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    isEdit
                            ? "Updated patient profile for " + saved.getFullName() + " (" + saved.getId() + ")."
                            : "Registered new patient " + saved.getFullName() + " with ID " + saved.getId() + "."
            );
        }
    }

    private void refreshPatients() {
        if (facade == null) {
            return;
        }
        try {
            List<Patient> fetched = new ArrayList<>(facade.getPatientService().getAllPatients());
            fetched.sort(Comparator.comparing(Patient::getId, Comparator.nullsLast(String::compareToIgnoreCase)));
            this.allPatients = fetched;
            applyFilters();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Patients", e);
        }
    }

    private void applyFilters() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String selectedStatus = statusFilterCombo.getValue();

        List<Patient> filtered = allPatients.stream()
                .filter(patient -> {
                    if (STATUS_ACTIVE.equals(selectedStatus) && !patient.isActive()) {
                        return false;
                    }
                    if (STATUS_INACTIVE.equals(selectedStatus) && patient.isActive()) {
                        return false;
                    }
                    if (query.isEmpty()) {
                        return true;
                    }
                    return containsIgnoreCase(patient.getId(), query)
                            || containsIgnoreCase(patient.getFullName(), query)
                            || containsIgnoreCase(patient.getPhone(), query);
                })
                .toList();

        Patient previousSelection = patientsTable.getSelectionModel().getSelectedItem();
        String previousSelectedId = previousSelection != null ? previousSelection.getId() : null;

        patientsTable.setItems(FXCollections.observableArrayList(filtered));
        if (previousSelectedId != null) {
            filtered.stream()
                    .filter(p -> previousSelectedId.equals(p.getId()))
                    .findFirst()
                    .ifPresent(p -> patientsTable.getSelectionModel().select(p));
        }
        patientsTable.refresh();

        countLabel.setText("Showing " + filtered.size() + " of " + allPatients.size()
                + (allPatients.size() == 1 ? " patient" : " patients"));
        updateSelectionButton(patientsTable.getSelectionModel().getSelectedItem());
    }

    private void selectPatientById(String patientId) {
        if (patientId == null) {
            return;
        }
        patientsTable.getItems().stream()
                .filter(p -> patientId.equals(p.getId()))
                .findFirst()
                .ifPresent(p -> patientsTable.getSelectionModel().select(p));
    }

    private void configureFilters() {
        statusFilterCombo.setItems(FXCollections.observableArrayList(STATUS_ALL, STATUS_ACTIVE, STATUS_INACTIVE));
        statusFilterCombo.setValue(STATUS_ALL);

        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        statusFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
    }

    private void configureTable() {
        patientsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        patientsTable.setPlaceholder(new Label("No patients match the current search."));

        idCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getId())));
        fullNameCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getFullName())));
        dobAgeCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(formatDobAndAge(cellData.getValue())));
        phoneCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getPhone())));

        allergiesCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(nullToEmpty(cellData.getValue().getAllergies())));
        allergiesCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String allergies, boolean empty) {
                super.updateItem(allergies, empty);
                if (empty) {
                    setGraphic(null);
                    setText(null);
                    setTooltip(null);
                } else if (allergies == null || allergies.isBlank()) {
                    setGraphic(UiDialogs.createBadge("None", "badge-muted"));
                    setText(null);
                    setTooltip(null);
                } else {
                    String trimmed = allergies.trim();
                    String preview = trimmed.length() > 18 ? trimmed.substring(0, 18) + "..." : trimmed;
                    Label badge = UiDialogs.createBadge("! " + preview, "badge-warning");
                    setGraphic(badge);
                    setText(null);
                    setTooltip(new Tooltip(trimmed));
                }
            }
        });

        emergencyCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getEmergencyContact())));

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
                            active ? "status-active" : "status-inactive"
                    ));
                    setText(null);
                }
            }
        });

        actionCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue()));
        actionCol.setSortable(false);
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = new Button("Edit");

            {
                editBtn.getStyleClass().setAll("button", "btn-secondary", "btn-sm");
                editBtn.setOnAction(event -> {
                    Patient item = getItem();
                    if (item != null) {
                        openPatientDialog(item);
                    }
                });
            }

            @Override
            protected void updateItem(Patient patient, boolean empty) {
                super.updateItem(patient, empty);
                if (empty || patient == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(editBtn);
                    setText(null);
                }
            }
        });

        patientsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) ->
                updateSelectionButton(newVal));
    }

    private void updateSelectionButton(Patient selected) {
        editSelectedButton.setDisable(selected == null);
    }

    private String formatDobAndAge(Patient patient) {
        if (patient == null || patient.getDateOfBirth() == null) {
            return "—";
        }
        return patient.getDateOfBirth().format(DOB_FORMAT) + " (" + patient.getAge() + " yrs)";
    }

    private void addFormRow(GridPane grid, int row, String labelText, Node field) {
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");
        label.setMinWidth(125);
        GridPane.setHgrow(field, Priority.ALWAYS);
        grid.add(label, 0, row);
        grid.add(field, 1, row);
    }

    private boolean containsIgnoreCase(String value, String queryLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(queryLower);
    }

    private String safeText(String text) {
        return (text == null || text.isBlank()) ? "—" : text.trim();
    }

    private String nullToEmpty(String text) {
        return text == null ? "" : text;
    }

    private String trimToEmpty(String text) {
        return text == null ? "" : text.trim();
    }

    private Window getWindow() {
        Node node = patientsTable != null ? patientsTable : registerPatientButton;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

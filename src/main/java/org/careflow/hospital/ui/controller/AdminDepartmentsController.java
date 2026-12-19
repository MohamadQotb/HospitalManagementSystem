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
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Controller for Admin Department Management: view departments with assigned doctor counts,
 * add or edit departments, and delete unreferenced departments via {@link HospitalFacade}.
 */
public class AdminDepartmentsController {

    @FXML private TextField searchField;
    @FXML private Button refreshButton;
    @FXML private Button addDepartmentButton;
    @FXML private Label statusBannerLabel;
    @FXML private Label countLabel;
    @FXML private Button editSelectedButton;
    @FXML private Button deleteSelectedButton;

    @FXML private TableView<Department> departmentsTable;
    @FXML private TableColumn<Department, String> idCol;
    @FXML private TableColumn<Department, String> nameCol;
    @FXML private TableColumn<Department, String> descriptionCol;
    @FXML private TableColumn<Department, Long> doctorCountCol;
    @FXML private TableColumn<Department, Department> actionsCol;

    private MainLayoutController mainLayout;
    private HospitalFacade facade;
    private DisplayLookup displayLookup;

    private List<Department> allDepartments = new ArrayList<>();
    private Map<String, Long> doctorCountsByDeptId = new HashMap<>();
    private Map<String, String> departmentNameMap = new HashMap<>();

    @FXML
    private void initialize() {
        UiDialogs.clearBanner(statusBannerLabel);
        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        configureTable();
    }

    public void init(MainLayoutController mainLayout) {
        this.mainLayout = Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        this.displayLookup = mainLayout.getDisplayLookup();
        refreshDepartments();
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        refreshDepartments();
    }

    @FXML
    private void handleAddDepartment() {
        openDepartmentDialog(null);
    }

    @FXML
    private void handleEditSelected() {
        Department selected = departmentsTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            openDepartmentDialog(selected);
        }
    }

    @FXML
    private void handleDeleteSelected() {
        Department selected = departmentsTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            deleteDepartment(selected);
        }
    }

    private void openDepartmentDialog(Department existing) {
        if (facade == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        boolean editMode = existing != null;
        Dialog<Department> dialog = new Dialog<>();
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.setTitle(editMode ? "Edit Department" : "New Department");
        dialog.setHeaderText(editMode
                ? "Update department " + safeText(existing.getId())
                : "Create a new hospital department");
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        ButtonType saveBtnType = new ButtonType(editMode ? "Save Changes" : "Create Department", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, saveBtnType);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setMaxWidth(Double.MAX_VALUE);
        UiDialogs.clearBanner(errorBanner);

        TextField nameField = new TextField(editMode ? safeEmpty(existing.getName()) : "");
        nameField.setPromptText("e.g. Cardiology");

        TextArea descriptionArea = new TextArea(editMode ? safeEmpty(existing.getDescription()) : "");
        descriptionArea.setPromptText("Brief description of clinical services offered...");
        descriptionArea.setPrefRowCount(3);
        descriptionArea.setWrapText(true);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(8, 4, 4, 4));
        grid.setPrefWidth(430);

        addFormRow(grid, 0, "Name *", nameField);
        addFormRow(grid, 1, "Description", descriptionArea);

        VBox content = new VBox(12, errorBanner, grid);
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

        final Department[] savedHolder = new Department[1];
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            UiDialogs.markFieldError(nameField, false);

            if (!UiDialogs.validateRequiredField(nameField, "Department Name", errorBanner)) {
                event.consume();
                return;
            }

            try {
                if (editMode) {
                    savedHolder[0] = facade.getDepartmentService().updateDepartment(
                            existing.getId(),
                            nameField.getText().trim(),
                            descriptionArea.getText()
                    );
                } else {
                    savedHolder[0] = facade.getDepartmentService().addDepartment(
                            nameField.getText().trim(),
                            descriptionArea.getText()
                    );
                }
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                event.consume();
            }
        });

        dialog.setResultConverter(buttonType -> buttonType == saveBtnType ? savedHolder[0] : null);

        Optional<Department> result = dialog.showAndWait();
        if (result.isPresent() && result.get() != null) {
            Department saved = result.get();
            refreshDepartments();
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    (editMode ? "Updated department " : "Created department ")
                            + saved.getName() + " (" + saved.getId() + ")."
            );
        }
    }

    private void deleteDepartment(Department dept) {
        if (facade == null || dept == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        String deptLabel = departmentNameMap.getOrDefault(
                dept.getId(),
                displayLookup != null ? displayLookup.departmentName(dept.getId()) : safeText(dept.getName())
        );

        boolean confirmed = UiDialogs.confirmDestructive(
                getWindow(),
                "Delete Department",
                "Delete department \"" + deptLabel + "\"?",
                "This will permanently remove " + deptLabel + " (" + dept.getId() + "). "
                        + "Departments referenced by doctors or appointments cannot be deleted.",
                "Delete Department"
        );
        if (!confirmed) {
            return;
        }

        try {
            facade.deleteDepartment(dept.getId());
            refreshDepartments();
            UiDialogs.showSuccessBanner(statusBannerLabel, "Deleted department " + deptLabel + " (" + dept.getId() + ").");
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Cannot Delete Department", e);
        }
    }

    private void refreshDepartments() {
        if (facade == null) {
            return;
        }
        try {
            List<Department> fetched = new ArrayList<>(facade.getDepartmentService().getAllDepartments());
            fetched.sort(Comparator.comparing(Department::getId, Comparator.nullsLast(String::compareToIgnoreCase)));
            this.allDepartments = fetched;
            this.departmentNameMap = displayLookup != null ? displayLookup.departmentNameMap() : Map.of();

            Map<String, Long> counts = new HashMap<>();
            List<Doctor> doctors = facade.getDoctorService().getAllDoctors();
            for (Doctor doctor : doctors) {
                if (doctor != null && doctor.getDepartmentId() != null && !doctor.getDepartmentId().isBlank()) {
                    counts.merge(doctor.getDepartmentId().trim(), 1L, Long::sum);
                }
            }
            this.doctorCountsByDeptId = counts;

            applyFilters();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Departments", e);
        }
    }

    private void applyFilters() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<Department> filtered = allDepartments.stream()
                .filter(dept -> {
                    if (query.isEmpty()) {
                        return true;
                    }
                    return containsIgnoreCase(dept.getId(), query)
                            || containsIgnoreCase(dept.getName(), query)
                            || containsIgnoreCase(dept.getDescription(), query);
                })
                .toList();

        Department previousSelection = departmentsTable.getSelectionModel().getSelectedItem();
        String previousSelectedId = previousSelection != null ? previousSelection.getId() : null;

        departmentsTable.setItems(FXCollections.observableArrayList(filtered));
        if (previousSelectedId != null) {
            filtered.stream()
                    .filter(d -> previousSelectedId.equals(d.getId()))
                    .findFirst()
                    .ifPresent(d -> departmentsTable.getSelectionModel().select(d));
        }
        departmentsTable.refresh();

        countLabel.setText("Showing " + filtered.size() + " of " + allDepartments.size()
                + (allDepartments.size() == 1 ? " department" : " departments"));
        updateSelectionButtons(departmentsTable.getSelectionModel().getSelectedItem());
    }

    private void configureTable() {
        departmentsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        departmentsTable.setPlaceholder(new Label("No departments found. Click \"+ New Department\" to add one."));

        idCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getId())));

        nameCol.setCellValueFactory(cellData -> {
            Department dept = cellData.getValue();
            String resolved = departmentNameMap.getOrDefault(
                    dept.getId(),
                    displayLookup != null ? displayLookup.departmentName(dept.getId()) : safeText(dept.getName())
            );
            return new ReadOnlyStringWrapper(resolved);
        });

        descriptionCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                safeText(cellData.getValue().getDescription())
        ));

        doctorCountCol.setCellValueFactory(cellData -> {
            String deptId = cellData.getValue().getId();
            long count = deptId != null ? doctorCountsByDeptId.getOrDefault(deptId, 0L) : 0L;
            return new ReadOnlyObjectWrapper<>(count);
        });
        doctorCountCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Long count, boolean empty) {
                super.updateItem(count, empty);
                if (empty || count == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    String label = count + (count == 1 ? " doctor" : " doctors");
                    String tone = count > 0 ? "badge-info" : "badge-muted";
                    setGraphic(UiDialogs.createBadge(label, tone));
                    setText(null);
                }
            }
        });

        actionsCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue()));
        actionsCol.setSortable(false);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = new Button("Edit");
            private final Button deleteBtn = new Button("Delete");
            private final HBox box = new HBox(6, editBtn, deleteBtn);

            {
                box.setAlignment(Pos.CENTER_LEFT);
                editBtn.getStyleClass().addAll("btn-secondary", "btn-sm");
                deleteBtn.getStyleClass().addAll("btn-danger-outline", "btn-sm");

                editBtn.setOnAction(event -> {
                    Department item = getItem();
                    if (item != null) {
                        openDepartmentDialog(item);
                    }
                });
                deleteBtn.setOnAction(event -> {
                    Department item = getItem();
                    if (item != null) {
                        deleteDepartment(item);
                    }
                });
            }

            @Override
            protected void updateItem(Department dept, boolean empty) {
                super.updateItem(dept, empty);
                if (empty || dept == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(box);
                    setText(null);
                }
            }
        });

        departmentsTable.setRowFactory(tv -> {
            TableRow<Department> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openDepartmentDialog(row.getItem());
                }
            });
            return row;
        });

        departmentsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) ->
                updateSelectionButtons(newVal));
    }

    private void updateSelectionButtons(Department selected) {
        boolean hasSelection = selected != null;
        editSelectedButton.setDisable(!hasSelection);
        deleteSelectedButton.setDisable(!hasSelection);
    }

    private void addFormRow(GridPane grid, int row, String labelText, Node field) {
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");
        label.setMinWidth(95);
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

    private String safeEmpty(String text) {
        return text == null ? "" : text.trim();
    }

    private Window getWindow() {
        Node node = departmentsTable != null ? departmentsTable : addDepartmentButton;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

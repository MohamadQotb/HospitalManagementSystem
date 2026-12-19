package org.careflow.hospital.ui.controller;

import javafx.application.Platform;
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
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class PharmacyInventoryController {
    private static final String FILTER_ALL = "All Stock";
    private static final String FILTER_IN_STOCK = "In Stock";
    private static final String FILTER_LOW_STOCK = "Low Stock";
    private static final String FILTER_OUT_OF_STOCK = "Out of Stock";

    @FXML private TextField searchField;
    @FXML private ComboBox<String> stockFilterCombo;
    @FXML private Button refreshButton;
    @FXML private Button restockSelectedButton;
    @FXML private Button addMedicationButton;
    @FXML private Label statusBannerLabel;
    @FXML private Label countLabel;
    @FXML private Label lowStockSummaryBadge;

    @FXML private TableView<Medication> inventoryTable;
    @FXML private TableColumn<Medication, String> idCol;
    @FXML private TableColumn<Medication, String> nameCol;
    @FXML private TableColumn<Medication, String> categoryCol;
    @FXML private TableColumn<Medication, String> unitPriceCol;
    @FXML private TableColumn<Medication, Integer> stockQtyCol;
    @FXML private TableColumn<Medication, Integer> reorderLevelCol;
    @FXML private TableColumn<Medication, String> statusCol;

    private HospitalFacade facade;
    private final HospitalEventListener eventListener = this::onHospitalEvent;

    @FXML
    private void initialize() {
        stockFilterCombo.setItems(FXCollections.observableArrayList(
                FILTER_ALL, FILTER_IN_STOCK, FILTER_LOW_STOCK, FILTER_OUT_OF_STOCK
        ));
        stockFilterCombo.getSelectionModel().select(FILTER_ALL);

        configureTable();

        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFiltersAndRefresh(true));
        stockFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFiltersAndRefresh(true));
        inventoryTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, newVal) -> restockSelectedButton.setDisable(newVal == null));

        inventoryTable.setRowFactory(tv -> {
            TableRow<Medication> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openMedicationDialog(row.getItem());
                }
            });
            return row;
        });

        restockSelectedButton.setDisable(true);
    }

    public void init(MainLayoutController mainLayout) {
        Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();

        mainLayout.registerViewListener(eventListener);
        applyFiltersAndRefresh(false);
    }

    private void onHospitalEvent(HospitalEvent event) {
        if (event == null || event.getType() == null) {
            return;
        }
        EventType type = event.getType();
        if (type == EventType.PRESCRIPTION_DISPENSED || type == EventType.LOW_STOCK_ALERT) {
            Platform.runLater(() -> applyFiltersAndRefresh(true));
        }
    }

    private void configureTable() {
        idCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(safeText(cell.getValue().getId())));
        nameCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(safeText(cell.getValue().getName())));
        categoryCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(safeText(cell.getValue().getCategory())));
        unitPriceCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                String.format(Locale.US, "$%.2f", cell.getValue().getUnitPrice())));
        stockQtyCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStockQuantity()));
        reorderLevelCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getReorderLevel()));

        statusCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(stockLabel(cell.getValue())));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String label, boolean empty) {
                super.updateItem(label, empty);
                if (empty || label == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    String badgeClass = switch (label) {
                        case FILTER_OUT_OF_STOCK -> "stock-out-of-stock";
                        case FILTER_LOW_STOCK -> "stock-low-stock";
                        default -> "stock-in-stock";
                    };
                    setGraphic(UiDialogs.createBadge(label, badgeClass));
                    setText(null);
                }
            }
        });
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        applyFiltersAndRefresh(true);
    }

    @FXML
    private void handleAddMedication() {
        openMedicationDialog(null);
    }

    @FXML
    private void handleRestockSelected() {
        Medication selected = inventoryTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            openMedicationDialog(selected);
        }
    }

    private void openMedicationDialog(Medication existing) {
        boolean isRestock = existing != null;

        Dialog<Medication> dialog = new Dialog<>();
        Window owner = getWindow();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(isRestock ? "Restock Medication" : "Add New Medication");
        dialog.setHeaderText(isRestock
                ? "Add stock to " + existing.getName() + " (" + existing.getId() + ")"
                : "Register a new medication (ID will be generated automatically)");

        ButtonType saveType = new ButtonType(
                isRestock ? "Add Stock" : "Add Medication",
                ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(12, 14, 10, 14));

        TextField nameField = new TextField(isRestock ? safeRaw(existing.getName()) : "");
        nameField.setPromptText("e.g., Amoxicillin 500mg");
        nameField.setDisable(isRestock);

        TextField categoryField = new TextField(isRestock ? safeRaw(existing.getCategory()) : "");
        categoryField.setPromptText("e.g., Antibiotic");
        categoryField.setDisable(isRestock);

        TextField priceField = new TextField(isRestock
                ? String.format(Locale.US, "%.2f", existing.getUnitPrice()) : "");
        priceField.setPromptText("e.g., 12.50");
        priceField.setDisable(isRestock);

        Spinner<Integer> qtySpinner = new Spinner<>(1, 100000, isRestock ? 20 : 50);
        qtySpinner.setEditable(true);
        qtySpinner.setMaxWidth(Double.MAX_VALUE);

        Spinner<Integer> reorderSpinner = new Spinner<>(1, 10000, isRestock ? Math.max(1, existing.getReorderLevel()) : 10);
        reorderSpinner.setEditable(true);
        reorderSpinner.setDisable(isRestock);
        reorderSpinner.setMaxWidth(Double.MAX_VALUE);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
        errorBanner.setMaxWidth(Double.MAX_VALUE);

        int row = 0;
        if (isRestock) {
            Label currentStockInfo = new Label(
                    "Current stock: " + existing.getStockQuantity()
                            + "   •   Reorder level: " + existing.getReorderLevel()
                            + "   •   Unit price: " + String.format(Locale.US, "$%.2f", existing.getUnitPrice()));
            currentStockInfo.getStyleClass().add("muted-text");
            grid.add(currentStockInfo, 0, row++, 2, 1);
        }

        grid.add(new Label("Medication Name *"), 0, row);
        grid.add(nameField, 1, row++);
        grid.add(new Label("Category"), 0, row);
        grid.add(categoryField, 1, row++);
        grid.add(new Label("Unit Price ($) *"), 0, row);
        grid.add(priceField, 1, row++);
        grid.add(new Label(isRestock ? "Quantity to Add *" : "Initial Stock Qty *"), 0, row);
        grid.add(qtySpinner, 1, row++);
        grid.add(new Label("Reorder Level *"), 0, row);
        grid.add(reorderSpinner, 1, row++);

        GridPane.setHgrow(nameField, Priority.ALWAYS);
        GridPane.setHgrow(categoryField, Priority.ALWAYS);
        GridPane.setHgrow(priceField, Priority.ALWAYS);

        VBox content = new VBox(10, errorBanner, grid);
        content.setPrefWidth(430);
        dialog.getDialogPane().setContent(content);

        Button saveButton = (Button) dialog.getDialogPane().lookupButton(saveType);
        saveButton.getStyleClass().add("btn-primary");

        final Medication[] savedResult = new Medication[1];
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            try {
                qtySpinner.increment(0);
                reorderSpinner.increment(0);
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, "Quantity and reorder level must be valid whole numbers.");
                event.consume();
                return;
            }

            if (!isRestock && !UiDialogs.validateRequiredField(nameField, "Medication name", errorBanner)) {
                event.consume();
                return;
            }

            double unitPrice;
            if (isRestock) {
                unitPrice = existing.getUnitPrice();
            } else {
                String priceText = priceField.getText() == null ? "" : priceField.getText().trim();
                try {
                    unitPrice = Double.parseDouble(priceText);
                    if (Double.isNaN(unitPrice) || Double.isInfinite(unitPrice) || unitPrice < 0) {
                        throw new NumberFormatException("Negative price");
                    }
                    UiDialogs.markFieldError(priceField, false);
                } catch (NumberFormatException ex) {
                    UiDialogs.markFieldError(priceField, true);
                    UiErrorHandler.showInlineError(errorBanner, "Enter a valid non-negative unit price.");
                    event.consume();
                    return;
                }
            }

            int qty = qtySpinner.getValue() == null ? 0 : qtySpinner.getValue();
            int reorder = isRestock ? existing.getReorderLevel()
                    : (reorderSpinner.getValue() == null ? 0 : reorderSpinner.getValue());

            Medication payload = new Medication(
                    isRestock ? existing.getId() : null, // Blank/null ID lets IdGenerator produce MED-1001+
                    isRestock ? existing.getName() : nameField.getText().trim(),
                    isRestock ? existing.getCategory() : categoryField.getText().trim(),
                    qty,
                    reorder,
                    unitPrice
            );

            try {
                savedResult[0] = facade.getPharmacyService().addOrRestockMedication(payload);
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                event.consume();
            }
        });

        dialog.setResultConverter(btn -> btn == saveType ? savedResult[0] : null);
        dialog.showAndWait().ifPresent(saved -> {
            String msg = isRestock
                    ? "Restocked " + saved.getName() + " (" + saved.getId() + "). New stock: " + saved.getStockQuantity() + "."
                    : "Added " + saved.getName() + " (" + saved.getId() + ") with stock " + saved.getStockQuantity() + ".";
            UiDialogs.showSuccessBanner(statusBannerLabel, msg);
            applyFiltersAndRefresh(true, saved.getId());
        });
    }

    private void applyFiltersAndRefresh(boolean preserveSelection) {
        Medication current = inventoryTable.getSelectionModel().getSelectedItem();
        applyFiltersAndRefresh(preserveSelection, current != null ? current.getId() : null);
    }

    private void applyFiltersAndRefresh(boolean preserveSelection, String preferredId) {
        if (facade == null) {
            return;
        }
        try {
            String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
            String filter = stockFilterCombo.getValue() == null ? FILTER_ALL : stockFilterCombo.getValue();

            List<Medication> all = facade.getPharmacyService().getAllMedications();
            long lowOrOutCount = all.stream()
                    .filter(m -> m != null && (m.isLowStock() || m.isOutOfStock()))
                    .count();

            List<Medication> filtered = all.stream()
                    .filter(m -> matchesFilter(m, filter))
                    .filter(m -> matchesSearch(m, query))
                    .sorted(Comparator.comparing(Medication::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .toList();

            inventoryTable.setItems(FXCollections.observableArrayList(filtered));
            inventoryTable.refresh();

            countLabel.setText(filtered.size() + (filtered.size() == 1 ? " medication" : " medications"));
            lowStockSummaryBadge.setText(lowOrOutCount + " Low / Out");
            lowStockSummaryBadge.getStyleClass().setAll("badge", lowOrOutCount > 0 ? "badge-warning" : "badge-success");

            Medication toSelect = null;
            if (preserveSelection && preferredId != null) {
                toSelect = filtered.stream()
                        .filter(m -> preferredId.equals(m.getId()))
                        .findFirst()
                        .orElse(null);
            }
            if (toSelect != null) {
                inventoryTable.getSelectionModel().select(toSelect);
            } else {
                inventoryTable.getSelectionModel().clearSelection();
            }
            restockSelectedButton.setDisable(toSelect == null);
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Failed to Load Inventory", e);
        }
    }

    private boolean matchesFilter(Medication med, String filter) {
        if (med == null) {
            return false;
        }
        return switch (filter) {
            case FILTER_IN_STOCK -> !med.isLowStock() && !med.isOutOfStock();
            case FILTER_LOW_STOCK -> med.isLowStock();
            case FILTER_OUT_OF_STOCK -> med.isOutOfStock();
            default -> true;
        };
    }

    private boolean matchesSearch(Medication med, String query) {
        if (query.isEmpty()) {
            return true;
        }
        return contains(med.getId(), query)
                || contains(med.getName(), query)
                || contains(med.getCategory(), query);
    }

    private String stockLabel(Medication med) {
        if (med == null) {
            return "—";
        }
        if (med.isOutOfStock()) {
            return FILTER_OUT_OF_STOCK;
        }
        if (med.isLowStock()) {
            return FILTER_LOW_STOCK;
        }
        return FILTER_IN_STOCK;
    }

    private static boolean contains(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    private static String safeText(String value) {
        return (value == null || value.isBlank()) ? "—" : value.trim();
    }

    private static String safeRaw(String value) {
        return value == null ? "" : value;
    }

    private Window getWindow() {
        Node node = inventoryTable != null ? inventoryTable : searchField;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

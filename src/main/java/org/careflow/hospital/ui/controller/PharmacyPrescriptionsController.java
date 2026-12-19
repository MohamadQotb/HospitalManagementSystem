package org.careflow.hospital.ui.controller;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.careflow.hospital.exception.InsufficientStockException;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.model.PrescriptionStatus;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class PharmacyPrescriptionsController {
    private static final String FILTER_ACTIVE_PENDING = "Pending & Partial";
    private static final String FILTER_ALL = "All Prescriptions";
    private static final String FILTER_PENDING = "Pending";
    private static final String FILTER_PARTIAL = "Partially Dispensed";
    private static final String FILTER_DISPENSED = "Dispensed";
    private static final String FILTER_REJECTED = "Rejected";

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilterCombo;
    @FXML private Button refreshButton;
    @FXML private Button openInventoryButton;
    @FXML private Label statusBannerLabel;
    @FXML private Label countLabel;

    @FXML private TableView<Prescription> prescriptionsTable;
    @FXML private TableColumn<Prescription, String> rxIdCol;
    @FXML private TableColumn<Prescription, String> rxPatientCol;
    @FXML private TableColumn<Prescription, String> rxDoctorCol;
    @FXML private TableColumn<Prescription, String> rxDateCol;
    @FXML private TableColumn<Prescription, PrescriptionStatus> rxStatusCol;
    @FXML private TableColumn<Prescription, Integer> rxItemsCountCol;

    @FXML private Label detailStatusBadge;
    @FXML private Label detailInvoiceLabel;
    @FXML private Label detailPatientLabel;
    @FXML private Label detailDoctorLabel;
    @FXML private Label detailDateLabel;

    @FXML private TableView<PrescriptionItem> itemsTable;
    @FXML private TableColumn<PrescriptionItem, String> itemMedCol;
    @FXML private TableColumn<PrescriptionItem, Integer> itemPrescribedCol;
    @FXML private TableColumn<PrescriptionItem, Integer> itemDispensedCol;
    @FXML private TableColumn<PrescriptionItem, Integer> itemRemainingCol;
    @FXML private TableColumn<PrescriptionItem, String> itemStockCol;
    @FXML private TableColumn<PrescriptionItem, String> itemAvailCol;

    @FXML private Button rejectButton;
    @FXML private Button dispensePartialButton;
    @FXML private Button dispenseFullButton;

    private MainLayoutController mainLayout;
    private HospitalFacade facade;
    private DisplayLookup displayLookup;

    private Map<String, String> patientNames = new HashMap<>();
    private Map<String, String> doctorNames = new HashMap<>();
    private Map<String, Medication> medicationsById = new HashMap<>();

    private final HospitalEventListener eventListener = this::onHospitalEvent;

    @FXML
    private void initialize() {
        statusFilterCombo.setItems(FXCollections.observableArrayList(
                FILTER_ACTIVE_PENDING,
                FILTER_ALL,
                FILTER_PENDING,
                FILTER_PARTIAL,
                FILTER_DISPENSED,
                FILTER_REJECTED
        ));
        statusFilterCombo.getSelectionModel().select(FILTER_ACTIVE_PENDING);

        configurePrescriptionsTable();
        configureItemsTable();

        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFiltersAndRefresh(true));
        statusFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFiltersAndRefresh(true));
        prescriptionsTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, newVal) -> renderDetailPane(newVal));

        updateActionButtons(null);
    }

    public void init(MainLayoutController mainLayout) {
        this.mainLayout = Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        this.displayLookup = mainLayout.getDisplayLookup();

        mainLayout.registerViewListener(eventListener);
        reloadData(true);
    }

    private void onHospitalEvent(HospitalEvent event) {
        if (event == null || event.getType() == null) {
            return;
        }
        EventType type = event.getType();
        if (type == EventType.PRESCRIPTION_DISPENSED
                || type == EventType.CONSULTATION_COMPLETED
                || type == EventType.LOW_STOCK_ALERT) {
            Platform.runLater(() -> reloadData(true));
        }
    }

    private void configurePrescriptionsTable() {
        rxIdCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                safeText(cell.getValue().getId())));
        rxPatientCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                resolvePatientName(cell.getValue().getPatientId())));
        rxDoctorCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                resolveDoctorName(cell.getValue().getDoctorId())));
        rxDateCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                cell.getValue().getIssuedAt() != null
                        ? cell.getValue().getIssuedAt().format(DATE_TIME_FMT)
                        : "—"));
        rxItemsCountCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getItems() != null ? cell.getValue().getItems().size() : 0));

        rxStatusCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStatus()));
        rxStatusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(PrescriptionStatus status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(UiDialogs.createBadge(
                            UiDialogs.formatEnumLabel(status),
                            statusBadgeClass(status)));
                    setText(null);
                }
            }
        });
    }

    private void configureItemsTable() {
        itemMedCol.setCellValueFactory(cell -> {
            PrescriptionItem item = cell.getValue();
            String name = item.getMedicationName();
            if (name == null || name.isBlank()) {
                Medication med = medicationsById.get(item.getMedicationId());
                name = med != null ? med.getName() : item.getMedicationId();
            }
            return new ReadOnlyStringWrapper(safeText(name));
        });
        itemPrescribedCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getQuantityRequested()));
        itemDispensedCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getQuantityDispensed()));
        itemRemainingCol.setCellValueFactory(cell -> {
            int remaining = Math.max(0, cell.getValue().getQuantityRequested() - cell.getValue().getQuantityDispensed());
            return new ReadOnlyObjectWrapper<>(remaining);
        });
        itemStockCol.setCellValueFactory(cell -> {
            Medication med = medicationsById.get(cell.getValue().getMedicationId());
            return new ReadOnlyStringWrapper(med != null ? String.valueOf(med.getStockQuantity()) : "?");
        });
        itemAvailCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(availabilityLabel(cell.getValue())));
        itemAvailCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String label, boolean empty) {
                super.updateItem(label, empty);
                if (empty || label == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    String badgeClass = switch (label) {
                        case "OK" -> "stock-in-stock";
                        case "Low" -> "stock-low-stock";
                        case "Insufficient" -> "stock-out-of-stock";
                        case "Fulfilled" -> "badge-info";
                        default -> "badge-muted";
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
        reloadData(true);
    }

    @FXML
    private void handleOpenInventory() {
        if (mainLayout != null) {
            mainLayout.navigateTo("inventory");
        }
    }

    @FXML
    private void handleDispenseFull() {
        Prescription selected = prescriptionsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        executeDispense(selected, false);
    }

    @FXML
    private void handleDispensePartial() {
        Prescription selected = prescriptionsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        executeDispense(selected, true);
    }

    private void executeDispense(Prescription rx, boolean allowPartial) {
        try {
            Invoice updatedInvoice = facade.dispensePrescriptionAndBill(rx.getId(), allowPartial);
            Prescription refreshed = facade.getClinicalService().getPrescriptionById(rx.getId());
            String summary = formatInvoiceSummary(refreshed, updatedInvoice);
            UiDialogs.showSuccessBanner(statusBannerLabel, summary);
            reloadData(true, rx.getId());
            UiDialogs.showSuccess(getWindow(), "Prescription Dispensed", summary);
        } catch (InsufficientStockException e) {
            handleInsufficientStock(rx, allowPartial, e);
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Dispense Prescription", e);
        }
    }

    private void handleInsufficientStock(Prescription rx, boolean wasPartial, InsufficientStockException error) {
        if (!wasPartial) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            Window owner = getWindow();
            if (owner != null) {
                alert.initOwner(owner);
            }
            alert.setTitle("Insufficient Stock");
            alert.setHeaderText("Full Dispense Cannot Be Completed");
            alert.setContentText(error.getMessage()
                    + "\n\nWould you like to dispense available stock partially instead, or restock in Inventory?");

            ButtonType partialBtn = new ButtonType("Dispense Partial", ButtonBar.ButtonData.OK_DONE);
            ButtonType inventoryBtn = new ButtonType("Go to Inventory", ButtonBar.ButtonData.OTHER);
            ButtonType cancelBtn = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
            alert.getButtonTypes().setAll(partialBtn, inventoryBtn, cancelBtn);
            UiDialogs.applyStylesheet(alert.getDialogPane());

            Optional<ButtonType> choice = alert.showAndWait();
            if (choice.isPresent() && choice.get() == partialBtn) {
                executeDispense(rx, true);
            } else if (choice.isPresent() && choice.get() == inventoryBtn) {
                handleOpenInventory();
            } else {
                UiDialogs.showWarningBanner(statusBannerLabel, error.getMessage());
            }
        } else {
            UiDialogs.showWarningBanner(statusBannerLabel, error.getMessage());
            UiErrorHandler.showError(getWindow(), "Insufficient Stock", error);
        }
    }

    @FXML
    private void handleReject() {
        Prescription selected = prescriptionsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        String patientName = resolvePatientName(selected.getPatientId());
        boolean confirmed = UiDialogs.confirmDestructive(
                getWindow(),
                "Reject Prescription",
                "Reject prescription " + selected.getId() + "?",
                "This will mark the prescription for " + patientName + " as REJECTED and cannot be undone.",
                "Reject Prescription"
        );
        if (!confirmed) {
            return;
        }
        try {
            facade.getPharmacyService().rejectPrescription(selected.getId());
            UiDialogs.showSuccessBanner(statusBannerLabel,
                    "Prescription " + selected.getId() + " has been rejected.");
            reloadData(true, selected.getId());
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Reject Prescription", e);
        }
    }

    private void reloadData(boolean preserveSelection) {
        Prescription current = prescriptionsTable.getSelectionModel().getSelectedItem();
        reloadData(preserveSelection, current != null ? current.getId() : null);
    }

    private void reloadData(boolean preserveSelection, String preferredRxId) {
        if (facade == null) {
            return;
        }
        try {
            patientNames = displayLookup.patientNameMap();
            doctorNames = displayLookup.doctorNameMap();
            medicationsById = new HashMap<>();
            for (Medication med : facade.getPharmacyService().getAllMedications()) {
                if (med != null && med.getId() != null) {
                    medicationsById.put(med.getId(), med);
                }
            }
            applyFiltersAndRefresh(preserveSelection, preferredRxId);
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Failed to Load Prescriptions", e);
        }
    }

    private void applyFiltersAndRefresh(boolean preserveSelection) {
        Prescription current = prescriptionsTable.getSelectionModel().getSelectedItem();
        applyFiltersAndRefresh(preserveSelection, current != null ? current.getId() : null);
    }

    private void applyFiltersAndRefresh(boolean preserveSelection, String preferredRxId) {
        if (facade == null) {
            return;
        }
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String filter = statusFilterCombo.getValue() == null ? FILTER_ACTIVE_PENDING : statusFilterCombo.getValue();

        List<Prescription> all = facade.getClinicalService().getAllPrescriptions();
        List<Prescription> filtered = all.stream()
                .filter(rx -> matchesStatusFilter(rx, filter))
                .filter(rx -> matchesSearch(rx, query))
                .sorted(Comparator.comparing(
                        Prescription::getIssuedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        prescriptionsTable.setItems(FXCollections.observableArrayList(filtered));
        prescriptionsTable.refresh();
        countLabel.setText(filtered.size() + (filtered.size() == 1 ? " prescription" : " prescriptions"));

        Prescription toSelect = null;
        if (preserveSelection && preferredRxId != null) {
            toSelect = filtered.stream()
                    .filter(rx -> preferredRxId.equals(rx.getId()))
                    .findFirst()
                    .orElse(null);
        }
        if (toSelect != null) {
            prescriptionsTable.getSelectionModel().select(toSelect);
            renderDetailPane(toSelect);
        } else {
            prescriptionsTable.getSelectionModel().clearSelection();
            renderDetailPane(null);
        }
    }

    private boolean matchesStatusFilter(Prescription rx, String filter) {
        if (rx == null || rx.getStatus() == null) {
            return false;
        }
        return switch (filter) {
            case FILTER_ACTIVE_PENDING -> rx.getStatus() == PrescriptionStatus.PENDING
                    || rx.getStatus() == PrescriptionStatus.PARTIALLY_DISPENSED;
            case FILTER_PENDING -> rx.getStatus() == PrescriptionStatus.PENDING;
            case FILTER_PARTIAL -> rx.getStatus() == PrescriptionStatus.PARTIALLY_DISPENSED;
            case FILTER_DISPENSED -> rx.getStatus() == PrescriptionStatus.DISPENSED;
            case FILTER_REJECTED -> rx.getStatus() == PrescriptionStatus.REJECTED;
            default -> true;
        };
    }

    private boolean matchesSearch(Prescription rx, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String patient = resolvePatientName(rx.getPatientId()).toLowerCase(Locale.ROOT);
        String doctor = resolveDoctorName(rx.getDoctorId()).toLowerCase(Locale.ROOT);
        return contains(rx.getId(), query)
                || contains(rx.getConsultationId(), query)
                || patient.contains(query)
                || doctor.contains(query);
    }

    private void renderDetailPane(Prescription rx) {
        if (rx == null) {
            detailStatusBadge.setText("No Selection");
            detailStatusBadge.getStyleClass().setAll("badge", "badge-muted");
            detailInvoiceLabel.setText("Invoice: —");
            detailPatientLabel.setText("—");
            detailDoctorLabel.setText("—");
            detailDateLabel.setText("—");
            itemsTable.setItems(FXCollections.emptyObservableList());
            itemsTable.refresh();
            updateActionButtons(null);
            return;
        }

        detailStatusBadge.setText(UiDialogs.formatEnumLabel(rx.getStatus()));
        detailStatusBadge.getStyleClass().setAll("badge", statusBadgeClass(rx.getStatus()));
        detailPatientLabel.setText(resolvePatientName(rx.getPatientId()));
        detailDoctorLabel.setText(resolveDoctorName(rx.getDoctorId()));
        detailDateLabel.setText(rx.getIssuedAt() != null ? rx.getIssuedAt().format(DATE_TIME_FMT) : "—");

        String invoiceText = "Invoice: Not generated";
        if (rx.getConsultationId() != null && !rx.getConsultationId().isBlank()) {
            try {
                Optional<Invoice> invoiceOpt = facade.getBillingService()
                        .getInvoiceByConsultationId(rx.getConsultationId());
                if (invoiceOpt.isPresent()) {
                    Invoice inv = invoiceOpt.get();
                    invoiceText = String.format("Invoice: %s (%s • Bal $%.2f)",
                            inv.getId(),
                            UiDialogs.formatEnumLabel(inv.getStatus()),
                            inv.getRemainingBalance());
                }
            } catch (RuntimeException e) {
                invoiceText = "Invoice: Unavailable";
            }
        }
        detailInvoiceLabel.setText(invoiceText);

        itemsTable.setItems(FXCollections.observableArrayList(
                rx.getItems() != null ? rx.getItems() : List.of()));
        itemsTable.refresh();
        updateActionButtons(rx);
    }

    private void updateActionButtons(Prescription rx) {
        boolean canDispense = rx != null
                && (rx.getStatus() == PrescriptionStatus.PENDING
                || rx.getStatus() == PrescriptionStatus.PARTIALLY_DISPENSED);
        boolean canReject = rx != null && rx.getStatus() == PrescriptionStatus.PENDING;

        dispenseFullButton.setDisable(!canDispense);
        dispensePartialButton.setDisable(!canDispense);
        rejectButton.setDisable(!canReject);
    }

    private String availabilityLabel(PrescriptionItem item) {
        if (item == null) {
            return "—";
        }
        int owed = item.getQuantityRequested() - item.getQuantityDispensed();
        if (owed <= 0) {
            return "Fulfilled";
        }
        Medication med = medicationsById.get(item.getMedicationId());
        if (med == null) {
            return "Insufficient";
        }
        if (med.getStockQuantity() < owed) {
            return "Insufficient";
        }
        if (med.isLowStock() || (med.getStockQuantity() - owed) <= med.getReorderLevel()) {
            return "Low";
        }
        return "OK";
    }

    private String formatInvoiceSummary(Prescription rx, Invoice invoice) {
        return String.format(
                "Prescription %s is now %s. Updated Invoice %s — Total: $%.2f, Paid: $%.2f, Balance: $%.2f (%s).",
                rx.getId(),
                UiDialogs.formatEnumLabel(rx.getStatus()),
                invoice.getId(),
                invoice.getTotal(),
                invoice.getPaidAmount(),
                invoice.getRemainingBalance(),
                UiDialogs.formatEnumLabel(invoice.getStatus())
        );
    }

    private String statusBadgeClass(PrescriptionStatus status) {
        if (status == null) {
            return "badge-muted";
        }
        return switch (status) {
            case PENDING -> "status-pending";
            case PARTIALLY_DISPENSED -> "status-partially-dispensed";
            case DISPENSED -> "status-dispensed";
            case REJECTED -> "status-rejected";
        };
    }

    private String resolvePatientName(String patientId) {
        return patientNames.getOrDefault(patientId, displayLookup != null ? displayLookup.patientName(patientId) : safeText(patientId));
    }

    private String resolveDoctorName(String doctorId) {
        return doctorNames.getOrDefault(doctorId, displayLookup != null ? displayLookup.doctorName(doctorId) : safeText(doctorId));
    }

    private static boolean contains(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    private static String safeText(String value) {
        return (value == null || value.isBlank()) ? "—" : value.trim();
    }

    private Window getWindow() {
        Node node = prescriptionsTable != null ? prescriptionsTable : searchField;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

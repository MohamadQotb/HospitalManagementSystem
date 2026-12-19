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
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Invoice;
import org.careflow.hospital.model.InvoiceItem;
import org.careflow.hospital.model.InvoiceStatus;
import org.careflow.hospital.model.Payment;
import org.careflow.hospital.model.Prescription;
import org.careflow.hospital.model.PrescriptionStatus;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.service.finance.decorator.DiscountDecorator;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class BillingInvoicesController {
    private static final String FILTER_ALL = "All";
    private static final double TOLERANCE = 0.005;
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private record LineItemRow(String description, String quantity, String unitPrice, String amount, boolean isDiscount) {}

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilterCombo;
    @FXML private Button refreshButton;
    @FXML private Button applyDiscountButton;
    @FXML private Button recordPaymentButton;
    @FXML private Label statusBannerLabel;
    @FXML private Label countLabel;
    @FXML private Label outstandingSummaryLabel;

    @FXML private TableView<Invoice> invoicesTable;
    @FXML private TableColumn<Invoice, String> invIdCol;
    @FXML private TableColumn<Invoice, String> invPatientCol;
    @FXML private TableColumn<Invoice, String> invSubtotalCol;
    @FXML private TableColumn<Invoice, String> invDiscountCol;
    @FXML private TableColumn<Invoice, String> invTotalCol;
    @FXML private TableColumn<Invoice, String> invPaidCol;
    @FXML private TableColumn<Invoice, String> invBalanceCol;
    @FXML private TableColumn<Invoice, InvoiceStatus> invStatusCol;

    @FXML private Label detailInvoiceIdLabel;
    @FXML private Label detailStatusBadge;
    @FXML private Label detailPatientLabel;
    @FXML private Label detailSubtotalLabel;
    @FXML private Label detailDiscountLabel;
    @FXML private Label detailTotalLabel;
    @FXML private Label detailBalanceLabel;

    @FXML private TableView<LineItemRow> itemsTable;
    @FXML private TableColumn<LineItemRow, String> itemDescCol;
    @FXML private TableColumn<LineItemRow, String> itemQtyCol;
    @FXML private TableColumn<LineItemRow, String> itemUnitPriceCol;
    @FXML private TableColumn<LineItemRow, String> itemAmountCol;

    @FXML private TableView<Payment> paymentsTable;
    @FXML private TableColumn<Payment, String> payIdCol;
    @FXML private TableColumn<Payment, String> payMethodCol;
    @FXML private TableColumn<Payment, String> payAmountCol;
    @FXML private TableColumn<Payment, String> payDateCol;

    private HospitalFacade facade;
    private DisplayLookup displayLookup;
    private Map<String, String> patientNames = new HashMap<>();

    private final HospitalEventListener eventListener = this::onHospitalEvent;

    @FXML
    private void initialize() {
        statusFilterCombo.setItems(FXCollections.observableArrayList(
                FILTER_ALL,
                InvoiceStatus.UNPAID.name(),
                InvoiceStatus.PARTIALLY_PAID.name(),
                InvoiceStatus.PAID.name()
        ));
        statusFilterCombo.getSelectionModel().select(FILTER_ALL);

        configureInvoicesTable();
        configureItemsTable();
        configurePaymentsTable();

        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFiltersAndRefresh(true));
        statusFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFiltersAndRefresh(true));
        invoicesTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, newVal) -> renderDetailPanel(newVal));

        updateActionButtons(null);
    }

    public void init(MainLayoutController mainLayout) {
        Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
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
        if (type == EventType.PAYMENT_RECEIVED
                || type == EventType.PRESCRIPTION_DISPENSED
                || type == EventType.CONSULTATION_COMPLETED) {
            Platform.runLater(() -> reloadData(true));
        }
    }

    private void configureInvoicesTable() {
        invIdCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(safeText(cell.getValue().getId())));
        invPatientCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                resolvePatientName(cell.getValue().getPatientId())));
        invSubtotalCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(formatCurrency(cell.getValue().getSubtotal())));
        invDiscountCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(formatCurrency(cell.getValue().getDiscount())));
        invTotalCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(formatCurrency(cell.getValue().getTotal())));
        invPaidCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(formatCurrency(cell.getValue().getPaidAmount())));
        invBalanceCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(formatCurrency(cell.getValue().getRemainingBalance())));

        invStatusCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStatus()));
        invStatusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(InvoiceStatus status, boolean empty) {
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
        itemDescCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().description()));
        itemQtyCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().quantity()));
        itemUnitPriceCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().unitPrice()));
        itemAmountCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().amount()));
        itemAmountCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String amount, boolean empty) {
                super.updateItem(amount, empty);
                if (empty || amount == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(amount);
                    LineItemRow row = getTableRow() != null ? getTableRow().getItem() : null;
                    setStyle(row != null && row.isDiscount()
                            ? "-fx-text-fill: #B91C1C; -fx-font-weight: bold;"
                            : "");
                }
            }
        });
    }

    private void configurePaymentsTable() {
        payIdCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(safeText(cell.getValue().getId())));
        payMethodCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(safeText(cell.getValue().getPaymentMethod())));
        payAmountCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(formatCurrency(cell.getValue().getAmount())));
        payDateCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                cell.getValue().getPaidAt() != null
                        ? cell.getValue().getPaidAt().format(DATE_TIME_FMT)
                        : "—"));
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        reloadData(true);
    }

    @FXML
    private void handleApplyDiscount() {
        Invoice selected = invoicesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }

        Dialog<Invoice> dialog = new Dialog<>();
        Window owner = getWindow();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle("Apply Discount");
        dialog.setHeaderText("Apply discount to invoice " + selected.getId()
                + " (Current balance: " + formatCurrency(selected.getRemainingBalance()) + ")");

        ButtonType applyType = new ButtonType("Apply Discount", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(applyType, ButtonType.CANCEL);
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(12, 14, 10, 14));

        ComboBox<DiscountDecorator.DiscountType> typeCombo = new ComboBox<>(
                FXCollections.observableArrayList(DiscountDecorator.DiscountType.values()));
        typeCombo.getSelectionModel().select(DiscountDecorator.DiscountType.PERCENTAGE);
        typeCombo.setMaxWidth(Double.MAX_VALUE);

        TextField valueField = new TextField();
        valueField.setPromptText("e.g., 10 (for 10% or $10.00)");

        TextField reasonField = new TextField();
        reasonField.setPromptText("e.g., Insurance adjustment, staff discount");

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
        errorBanner.setMaxWidth(Double.MAX_VALUE);

        grid.add(new Label("Discount Type *"), 0, 0);
        grid.add(typeCombo, 1, 0);
        grid.add(new Label("Value *"), 0, 1);
        grid.add(valueField, 1, 1);
        grid.add(new Label("Reason"), 0, 2);
        grid.add(reasonField, 1, 2);

        GridPane.setHgrow(typeCombo, Priority.ALWAYS);
        GridPane.setHgrow(valueField, Priority.ALWAYS);
        GridPane.setHgrow(reasonField, Priority.ALWAYS);

        VBox content = new VBox(10, errorBanner, grid);
        content.setPrefWidth(420);
        dialog.getDialogPane().setContent(content);

        Button applyBtn = (Button) dialog.getDialogPane().lookupButton(applyType);
        applyBtn.getStyleClass().add("btn-primary");

        final Invoice[] updatedHolder = new Invoice[1];
        applyBtn.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            double value;
            try {
                value = Double.parseDouble(valueField.getText() == null ? "" : valueField.getText().trim());
                if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0) {
                    throw new NumberFormatException("Non-positive");
                }
                UiDialogs.markFieldError(valueField, false);
            } catch (NumberFormatException ex) {
                UiDialogs.markFieldError(valueField, true);
                UiErrorHandler.showInlineError(errorBanner, "Enter a valid positive discount value.");
                event.consume();
                return;
            }

            try {
                updatedHolder[0] = facade.getBillingService().applyDiscount(
                        selected.getId(),
                        value,
                        typeCombo.getValue(),
                        reasonField.getText()
                );
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                event.consume();
            }
        });

        dialog.setResultConverter(btn -> btn == applyType ? updatedHolder[0] : null);
        dialog.showAndWait().ifPresent(updated -> {
            UiDialogs.showSuccessBanner(statusBannerLabel,
                    String.format(Locale.US,
                            "Discount applied to %s. Total discount: $%.2f, new total: $%.2f, balance: $%.2f (%s).",
                            updated.getId(),
                            updated.getDiscount(),
                            updated.getTotal(),
                            updated.getRemainingBalance(),
                            UiDialogs.formatEnumLabel(updated.getStatus())));
            reloadData(true, updated.getId());
        });
    }

    @FXML
    private void handleRecordPayment() {
        Invoice selected = invoicesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }

        if (hasPendingPrescription(selected)) {
            boolean proceed = UiDialogs.confirm(
                    getWindow(),
                    "Pending Prescription Notice",
                    "This visit still has a prescription pending pharmacy dispensing.",
                    "If you record payment now, dispensing the prescription later will add medication charges "
                            + "to invoice " + selected.getId()
                            + " and reopen a PAID invoice as PARTIALLY PAID.\n\n"
                            + "Do you want to proceed with recording payment now?"
            );
            if (!proceed) {
                return;
            }
        }

        Dialog<Invoice> dialog = new Dialog<>();
        Window owner = getWindow();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle("Record Payment");
        dialog.setHeaderText("Record payment for invoice " + selected.getId()
                + " (Remaining balance: " + formatCurrency(selected.getRemainingBalance()) + ")");

        ButtonType payType = new ButtonType("Record Payment", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(payType, ButtonType.CANCEL);
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(12, 14, 10, 14));

        TextField amountField = new TextField(
                String.format(Locale.US, "%.2f", selected.getRemainingBalance()));
        amountField.setPromptText("Payment amount");

        ComboBox<String> methodCombo = new ComboBox<>(FXCollections.observableArrayList(
                "Cash", "Card", "Insurance", "Bank Transfer"
        ));
        methodCombo.getSelectionModel().selectFirst();
        methodCombo.setMaxWidth(Double.MAX_VALUE);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
        errorBanner.setMaxWidth(Double.MAX_VALUE);

        grid.add(new Label("Amount ($) *"), 0, 0);
        grid.add(amountField, 1, 0);
        grid.add(new Label("Payment Method *"), 0, 1);
        grid.add(methodCombo, 1, 1);

        GridPane.setHgrow(amountField, Priority.ALWAYS);
        GridPane.setHgrow(methodCombo, Priority.ALWAYS);

        VBox content = new VBox(10, errorBanner, grid);
        content.setPrefWidth(400);
        dialog.getDialogPane().setContent(content);

        Button payBtn = (Button) dialog.getDialogPane().lookupButton(payType);
        payBtn.getStyleClass().add("btn-primary");

        final Invoice[] updatedHolder = new Invoice[1];
        payBtn.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            double amount;
            try {
                amount = Double.parseDouble(amountField.getText() == null ? "" : amountField.getText().trim());
                if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) {
                    throw new NumberFormatException("Non-positive");
                }
                UiDialogs.markFieldError(amountField, false);
            } catch (NumberFormatException ex) {
                UiDialogs.markFieldError(amountField, true);
                UiErrorHandler.showInlineError(errorBanner, "Enter a valid positive payment amount.");
                event.consume();
                return;
            }

            try {
                updatedHolder[0] = facade.getBillingService().processPayment(
                        selected.getId(),
                        amount,
                        methodCombo.getValue()
                );
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                event.consume();
            }
        });

        dialog.setResultConverter(btn -> btn == payType ? updatedHolder[0] : null);
        dialog.showAndWait().ifPresent(updated -> {
            UiDialogs.showSuccessBanner(statusBannerLabel,
                    String.format(Locale.US,
                            "Payment recorded for %s. Paid: $%.2f, remaining balance: $%.2f (%s).",
                            updated.getId(),
                            updated.getPaidAmount(),
                            updated.getRemainingBalance(),
                            UiDialogs.formatEnumLabel(updated.getStatus())));
            reloadData(true, updated.getId());
        });
    }

    private void reloadData(boolean preserveSelection) {
        Invoice current = invoicesTable.getSelectionModel().getSelectedItem();
        reloadData(preserveSelection, current != null ? current.getId() : null);
    }

    private void reloadData(boolean preserveSelection, String preferredId) {
        if (facade == null) {
            return;
        }
        try {
            patientNames = displayLookup.patientNameMap();
            applyFiltersAndRefresh(preserveSelection, preferredId);
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Failed to Load Invoices", e);
        }
    }

    private void applyFiltersAndRefresh(boolean preserveSelection) {
        Invoice current = invoicesTable.getSelectionModel().getSelectedItem();
        applyFiltersAndRefresh(preserveSelection, current != null ? current.getId() : null);
    }

    private void applyFiltersAndRefresh(boolean preserveSelection, String preferredId) {
        if (facade == null) {
            return;
        }
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String statusFilter = statusFilterCombo.getValue() == null ? FILTER_ALL : statusFilterCombo.getValue();

        List<Invoice> all = facade.getBillingService().getAllInvoices();
        List<Invoice> filtered = all.stream()
                .filter(inv -> matchesStatus(inv, statusFilter))
                .filter(inv -> matchesSearch(inv, query))
                .sorted(Comparator.comparing(Invoice::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        double totalOutstanding = filtered.stream()
                .mapToDouble(Invoice::getRemainingBalance)
                .sum();

        invoicesTable.setItems(FXCollections.observableArrayList(filtered));
        invoicesTable.refresh();

        countLabel.setText(filtered.size() + (filtered.size() == 1 ? " invoice" : " invoices"));
        outstandingSummaryLabel.setText("Outstanding: " + formatCurrency(totalOutstanding));

        Invoice toSelect = null;
        if (preserveSelection && preferredId != null) {
            toSelect = filtered.stream()
                    .filter(inv -> preferredId.equals(inv.getId()))
                    .findFirst()
                    .orElse(null);
        }
        if (toSelect != null) {
            invoicesTable.getSelectionModel().select(toSelect);
            renderDetailPanel(toSelect);
        } else {
            invoicesTable.getSelectionModel().clearSelection();
            renderDetailPanel(null);
        }
    }

    private boolean matchesStatus(Invoice inv, String filter) {
        if (inv == null || inv.getStatus() == null) {
            return false;
        }
        return FILTER_ALL.equals(filter) || inv.getStatus().name().equals(filter);
    }

    private boolean matchesSearch(Invoice inv, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String patient = resolvePatientName(inv.getPatientId()).toLowerCase(Locale.ROOT);
        return contains(inv.getId(), query)
                || contains(inv.getConsultationId(), query)
                || patient.contains(query);
    }

    private void renderDetailPanel(Invoice invoice) {
        if (invoice == null) {
            detailInvoiceIdLabel.setText("Invoice Details");
            detailStatusBadge.setText("No Selection");
            detailStatusBadge.getStyleClass().setAll("badge", "badge-muted");
            detailPatientLabel.setText("—");
            detailSubtotalLabel.setText(formatCurrency(0.0));
            detailDiscountLabel.setText(formatCurrency(0.0));
            detailTotalLabel.setText(formatCurrency(0.0));
            detailBalanceLabel.setText(formatCurrency(0.0));
            itemsTable.setItems(FXCollections.emptyObservableList());
            itemsTable.refresh();
            paymentsTable.setItems(FXCollections.emptyObservableList());
            paymentsTable.refresh();
            updateActionButtons(null);
            return;
        }

        detailInvoiceIdLabel.setText("Invoice " + invoice.getId());
        detailStatusBadge.setText(UiDialogs.formatEnumLabel(invoice.getStatus()));
        detailStatusBadge.getStyleClass().setAll("badge", statusBadgeClass(invoice.getStatus()));
        detailPatientLabel.setText(resolvePatientName(invoice.getPatientId()));

        detailSubtotalLabel.setText(formatCurrency(invoice.getSubtotal()));
        detailDiscountLabel.setText(formatCurrency(invoice.getDiscount()));
        detailTotalLabel.setText(formatCurrency(invoice.getTotal()));
        detailBalanceLabel.setText(formatCurrency(invoice.getRemainingBalance()));

        List<LineItemRow> rows = new ArrayList<>();
        if (invoice.getItems() != null) {
            for (InvoiceItem item : invoice.getItems()) {
                rows.add(new LineItemRow(
                        safeText(item.getDescription()),
                        String.valueOf(item.getQuantity()),
                        formatCurrency(item.getUnitPrice()),
                        formatCurrency(item.getAmount()),
                        false
                ));
            }
        }
        if (invoice.getDiscount() > 0.0) {
            rows.add(new LineItemRow(
                    "Discount Applied",
                    "—",
                    "—",
                    "-" + formatCurrency(invoice.getDiscount()),
                    true
            ));
        }

        itemsTable.setItems(FXCollections.observableArrayList(rows));
        itemsTable.refresh();

        List<Payment> payments = invoice.getPayments() != null ? invoice.getPayments() : List.of();
        paymentsTable.setItems(FXCollections.observableArrayList(payments));
        paymentsTable.refresh();

        if (hasPendingPrescription(invoice)) {
            UiDialogs.showWarningBanner(statusBannerLabel,
                    "Note: A prescription for this consultation is still pending pharmacy dispensing. "
                            + "Dispensing it later will add medication charges to this invoice "
                            + "(moving a PAID invoice back to PARTIALLY_PAID).");
        } else if (statusBannerLabel.getStyleClass().contains("banner-warning")) {
            UiDialogs.clearBanner(statusBannerLabel);
        }

        updateActionButtons(invoice);
    }

    private boolean hasPendingPrescription(Invoice invoice) {
        if (facade == null || invoice == null
                || invoice.getConsultationId() == null || invoice.getConsultationId().isBlank()) {
            return false;
        }
        String consultationId = invoice.getConsultationId().trim();
        for (Prescription rx : facade.getClinicalService().getAllPrescriptions()) {
            if (rx != null && consultationId.equals(rx.getConsultationId())
                    && (rx.getStatus() == PrescriptionStatus.PENDING
                    || rx.getStatus() == PrescriptionStatus.PARTIALLY_DISPENSED)) {
                return true;
            }
        }
        return false;
    }

    private void updateActionButtons(Invoice invoice) {
        boolean actionable = invoice != null
                && invoice.getStatus() != InvoiceStatus.PAID
                && invoice.getRemainingBalance() >= TOLERANCE;
        applyDiscountButton.setDisable(!actionable);
        recordPaymentButton.setDisable(!actionable);
    }

    private String statusBadgeClass(InvoiceStatus status) {
        if (status == null) {
            return "badge-muted";
        }
        return switch (status) {
            case UNPAID -> "status-unpaid";
            case PARTIALLY_PAID -> "status-partially-paid";
            case PAID -> "status-paid";
        };
    }

    private String resolvePatientName(String patientId) {
        return patientNames.getOrDefault(patientId,
                displayLookup != null ? displayLookup.patientName(patientId) : safeText(patientId));
    }

    private static String formatCurrency(double value) {
        return String.format(Locale.US, "$%.2f", value);
    }

    private static boolean contains(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    private static String safeText(String value) {
        return (value == null || value.isBlank()) ? "—" : value.trim();
    }

    private Window getWindow() {
        Node node = invoicesTable != null ? invoicesTable : searchField;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

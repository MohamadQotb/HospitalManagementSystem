package org.careflow.hospital.ui.controller;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.InvoiceStatus;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.observer.HospitalEvent;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.service.finance.ReportService;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class BillingReportsController {
    private static final DateTimeFormatter AXIS_DATE_FMT = DateTimeFormatter.ofPattern("MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    @FXML private DatePicker startDatePicker;
    @FXML private DatePicker endDatePicker;
    @FXML private Button applyRangeButton;
    @FXML private Label lastUpdatedLabel;
    @FXML private Label statusBannerLabel;

    @FXML private Label totalRevenueValue;
    @FXML private Label revenueRangeSubtitle;
    @FXML private Label outstandingBalanceValue;
    @FXML private Label unpaidCountValue;
    @FXML private Label partialCountValue;
    @FXML private Label paidCountValue;

    @FXML private Label dailyRevenueSummaryLabel;
    @FXML private BarChart<String, Number> dailyRevenueChart;
    @FXML private CategoryAxis revenueXAxis;
    @FXML private NumberAxis revenueYAxis;
    @FXML private Label revenueEmptyLabel;

    @FXML private Label statusSummaryLabel;
    @FXML private PieChart invoiceStatusChart;
    @FXML private Label statusEmptyLabel;

    private HospitalFacade facade;
    private final HospitalEventListener eventListener = this::onHospitalEvent;

    @FXML
    private void initialize() {
        LocalDate today = LocalDate.now();
        startDatePicker.setValue(today.withDayOfMonth(1));
        endDatePicker.setValue(today);
    }

    public void init(MainLayoutController mainLayout) {
        Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();

        mainLayout.registerViewListener(eventListener);
        refreshReport();
    }

    private void onHospitalEvent(HospitalEvent event) {
        if (event == null || event.getType() == null) {
            return;
        }
        EventType type = event.getType();
        if (type == EventType.PAYMENT_RECEIVED
                || type == EventType.CONSULTATION_COMPLETED
                || type == EventType.PRESCRIPTION_DISPENSED) {
            Platform.runLater(this::refreshReport);
        }
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        refreshReport();
    }

    private void refreshReport() {
        if (facade == null) {
            return;
        }
        LocalDate start = startDatePicker.getValue();
        LocalDate end = endDatePicker.getValue();
        if (start == null || end == null) {
            UiErrorHandler.showInlineError(statusBannerLabel, "Both start and end dates are required.");
            return;
        }
        if (start.isAfter(end)) {
            UiErrorHandler.showInlineError(statusBannerLabel, "Start date cannot be after end date.");
            return;
        }

        try {
            ReportService reportService = facade.getReportService();

            double revenueInRange = reportService.getTotalRevenueBetween(start, end);
            double outstandingBalance = reportService.getTotalOutstandingBalance();
            Map<InvoiceStatus, Long> statusCounts = reportService.getInvoiceStatusCounts();
            Map<LocalDate, Double> dailyRevenue = reportService.getDailyRevenueBetween(start, end);

            long unpaidCount = statusCounts.getOrDefault(InvoiceStatus.UNPAID, 0L);
            long partialCount = statusCounts.getOrDefault(InvoiceStatus.PARTIALLY_PAID, 0L);
            long paidCount = statusCounts.getOrDefault(InvoiceStatus.PAID, 0L);
            long totalInvoices = unpaidCount + partialCount + paidCount;

            totalRevenueValue.setText(formatCurrency(revenueInRange));
            revenueRangeSubtitle.setText(start + " to " + end);
            outstandingBalanceValue.setText(formatCurrency(outstandingBalance));
            unpaidCountValue.setText(String.valueOf(unpaidCount));
            partialCountValue.setText(String.valueOf(partialCount));
            paidCountValue.setText(String.valueOf(paidCount));

            dailyRevenueSummaryLabel.setText("Total in range: " + formatCurrency(revenueInRange));
            renderDailyRevenueChart(dailyRevenue, revenueInRange);

            statusSummaryLabel.setText("Total: " + totalInvoices + (totalInvoices == 1 ? " invoice" : " invoices"));
            renderInvoiceStatusChart(statusCounts, totalInvoices);

            lastUpdatedLabel.setText("Updated " + LocalTime.now().format(TIME_FMT));
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Failed to Load Financial Reports", e);
        }
    }

    private void renderDailyRevenueChart(Map<LocalDate, Double> dailyRevenue, double totalInRange) {
        dailyRevenueChart.getData().clear();
        if (dailyRevenue == null || dailyRevenue.isEmpty() || totalInRange <= 0.0) {
            revenueEmptyLabel.setVisible(true);
            revenueEmptyLabel.setManaged(true);
            dailyRevenueChart.setVisible(false);
            return;
        }
        revenueEmptyLabel.setVisible(false);
        revenueEmptyLabel.setManaged(false);
        dailyRevenueChart.setVisible(true);

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.setName("Daily Revenue");
        for (Map.Entry<LocalDate, Double> entry : dailyRevenue.entrySet()) {
            series.getData().add(new XYChart.Data<>(
                    entry.getKey().format(AXIS_DATE_FMT),
                    entry.getValue()
            ));
        }
        dailyRevenueChart.getData().add(series);
    }

    private void renderInvoiceStatusChart(Map<InvoiceStatus, Long> statusCounts, long totalInvoices) {
        if (totalInvoices == 0) {
            invoiceStatusChart.setData(FXCollections.emptyObservableList());
            statusEmptyLabel.setVisible(true);
            statusEmptyLabel.setManaged(true);
            invoiceStatusChart.setVisible(false);
            return;
        }
        statusEmptyLabel.setVisible(false);
        statusEmptyLabel.setManaged(false);
        invoiceStatusChart.setVisible(true);

        var pieData = FXCollections.<PieChart.Data>observableArrayList();
        for (Map.Entry<InvoiceStatus, Long> entry : statusCounts.entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0) {
                pieData.add(new PieChart.Data(
                        UiDialogs.formatEnumLabel(entry.getKey()) + " (" + entry.getValue() + ")",
                        entry.getValue()
                ));
            }
        }
        invoiceStatusChart.setData(pieData);
    }

    private static String formatCurrency(double value) {
        return String.format(Locale.US, "$%.2f", value);
    }

    private Window getWindow() {
        Node node = startDatePicker != null ? startDatePicker : dailyRevenueChart;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

package org.careflow.hospital.ui.controller;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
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
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.service.finance.ReportService;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Controller for the Admin Hospital Dashboard showing KPI metrics, interactive charts,
 * low-stock medication alerts, and a live Observer-driven activity feed.
 */
public class AdminDashboardController {
    private static final int RECENT_ACTIVITY_LIMIT = 15;
    private static final DateTimeFormatter SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MMM d");
    private static final DateTimeFormatter TIMESTAMP_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    @FXML private Label lastUpdatedLabel;
    @FXML private Button refreshButton;

    @FXML private Label totalPatientsValue;
    @FXML private Label waitingQueueValue;
    @FXML private Label completedConsultationsValue;
    @FXML private Label consultationsSubtitleLabel;
    @FXML private Label monthlyRevenueValue;
    @FXML private Label todayRevenueLabel;
    @FXML private Label outstandingBalanceValue;

    @FXML private DatePicker revenueStartPicker;
    @FXML private DatePicker revenueEndPicker;
    @FXML private Label revenueRangeSummaryLabel;
    @FXML private BarChart<String, Number> dailyRevenueChart;
    @FXML private CategoryAxis revenueXAxis;
    @FXML private NumberAxis revenueYAxis;
    @FXML private Label revenueEmptyLabel;

    @FXML private DatePicker appointmentDatePicker;
    @FXML private Label appointmentStatusSummaryLabel;
    @FXML private PieChart appointmentStatusChart;
    @FXML private Label appointmentEmptyLabel;

    @FXML private BarChart<String, Number> departmentChart;
    @FXML private CategoryAxis departmentXAxis;
    @FXML private NumberAxis departmentYAxis;
    @FXML private Label departmentEmptyLabel;

    @FXML private Label lowStockCountBadge;
    @FXML private TableView<Medication> lowStockTable;
    @FXML private TableColumn<Medication, String> medNameCol;
    @FXML private TableColumn<Medication, String> medCategoryCol;
    @FXML private TableColumn<Medication, String> medStockCol;
    @FXML private TableColumn<Medication, Medication> medStatusCol;

    @FXML private Label activityCountLabel;
    @FXML private TableView<ActivityLog> recentActivityTable;
    @FXML private TableColumn<ActivityLog, String> activityTimeCol;
    @FXML private TableColumn<ActivityLog, EventType> activityTypeCol;
    @FXML private TableColumn<ActivityLog, String> activityDescCol;

    private MainLayoutController mainLayout;
    private HospitalFacade facade;
    private DisplayLookup displayLookup;

    @FXML
    private void initialize() {
        LocalDate today = LocalDate.now();
        revenueStartPicker.setValue(today.minusDays(6));
        revenueEndPicker.setValue(today);
        appointmentDatePicker.setValue(today);

        configureLowStockTable();
        configureActivityTable();
    }

    public void init(MainLayoutController mainLayout) {
        this.mainLayout = Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        this.displayLookup = mainLayout.getDisplayLookup();

        mainLayout.registerViewListener(event -> Platform.runLater(this::refreshAll));
        refreshAll();
    }

    @FXML
    private void handleRefresh() {
        refreshAll();
    }

    @FXML
    private void handleApplyRevenueRange() {
        if (facade == null) {
            return;
        }
        try {
            refreshDailyRevenueChart(facade.getReportService());
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Invalid Revenue Date Range", e);
        }
    }

    @FXML
    private void handleAppointmentDateChanged() {
        if (facade == null) {
            return;
        }
        try {
            refreshAppointmentStatusChart(facade.getReportService());
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Appointment Stats", e);
        }
    }

    private void refreshAll() {
        if (facade == null) {
            return;
        }
        try {
            ReportService reportService = facade.getReportService();
            refreshKpis(reportService);
            refreshDailyRevenueChart(reportService);
            refreshAppointmentStatusChart(reportService);
            refreshDepartmentChart(reportService);
            refreshLowStockAlerts(reportService);
            refreshRecentActivity(reportService);

            lastUpdatedLabel.setText("Last updated at " + LocalDateTime.now().format(CLOCK_FMT));
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Refresh Dashboard", e);
        }
    }

    private void refreshKpis(ReportService reportService) {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);

        long totalPatients = reportService.getTotalPatients();
        long waitingQueue = reportService.getWaitingPatientsCount();
        long completedToday = reportService.getCompletedConsultationsCount(today);
        double monthRevenue = reportService.getTotalRevenueBetween(monthStart, today);
        double todayRevenue = reportService.getTotalRevenueBetween(today, today);
        double outstandingBalance = reportService.getTotalOutstandingBalance();

        totalPatientsValue.setText(String.valueOf(totalPatients));
        waitingQueueValue.setText(String.valueOf(waitingQueue));
        completedConsultationsValue.setText(String.valueOf(completedToday));
        consultationsSubtitleLabel.setText("Completed on " + today.format(SHORT_DATE_FMT));
        monthlyRevenueValue.setText(formatCurrency(monthRevenue));
        todayRevenueLabel.setText("Today: " + formatCurrency(todayRevenue));
        outstandingBalanceValue.setText(formatCurrency(outstandingBalance));
    }

    private void refreshDailyRevenueChart(ReportService reportService) {
        LocalDate start = revenueStartPicker.getValue();
        LocalDate end = revenueEndPicker.getValue();
        Map<LocalDate, Double> dailyRevenue = reportService.getDailyRevenueBetween(start, end);

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.setName("Revenue");

        double rangeTotal = 0.0;
        for (Map.Entry<LocalDate, Double> entry : dailyRevenue.entrySet()) {
            double amount = entry.getValue() != null ? entry.getValue() : 0.0;
            rangeTotal += amount;
            series.getData().add(new XYChart.Data<>(entry.getKey().format(SHORT_DATE_FMT), amount));
        }

        dailyRevenueChart.getData().clear();
        revenueRangeSummaryLabel.setText("Range total: " + formatCurrency(rangeTotal));

        boolean hasPositiveRevenue = rangeTotal > 0.0;
        if (hasPositiveRevenue) {
            dailyRevenueChart.getData().add(series);
        }
        dailyRevenueChart.setVisible(hasPositiveRevenue);
        revenueEmptyLabel.setVisible(!hasPositiveRevenue);
        revenueEmptyLabel.setManaged(!hasPositiveRevenue);
    }

    private void refreshAppointmentStatusChart(ReportService reportService) {
        LocalDate selectedDate = appointmentDatePicker.getValue() != null
                ? appointmentDatePicker.getValue()
                : LocalDate.now();
        Map<String, Long> stats = reportService.getAppointmentStatsForDate(selectedDate);
        long total = stats.getOrDefault("TOTAL", 0L);

        ObservableList<PieChart.Data> pieData = FXCollections.observableArrayList();
        for (AppointmentStatus status : AppointmentStatus.values()) {
            long count = stats.getOrDefault(status.name(), 0L);
            if (count > 0) {
                pieData.add(new PieChart.Data(UiDialogs.formatEnumLabel(status) + " (" + count + ")", count));
            }
        }

        appointmentStatusChart.setData(pieData);
        appointmentStatusSummaryLabel.setText(
                "Total: " + total + (total == 1 ? " appointment" : " appointments")
                        + " on " + selectedDate.format(SHORT_DATE_FMT)
        );

        boolean empty = pieData.isEmpty();
        appointmentStatusChart.setVisible(!empty);
        appointmentEmptyLabel.setVisible(empty);
        appointmentEmptyLabel.setManaged(empty);
    }

    private void refreshDepartmentChart(ReportService reportService) {
        Map<String, Long> countsByDeptId = reportService.getAppointmentCountsByDepartmentId();
        Map<String, String> deptNames = displayLookup.departmentNameMap();

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.setName("Appointments");

        for (Map.Entry<String, Long> entry : countsByDeptId.entrySet()) {
            String deptId = entry.getKey();
            String deptName = deptNames.getOrDefault(deptId, displayLookup.departmentName(deptId));
            long count = entry.getValue() != null ? entry.getValue() : 0L;
            series.getData().add(new XYChart.Data<>(deptName, count));
        }

        departmentChart.getData().clear();
        boolean empty = series.getData().isEmpty();
        if (!empty) {
            departmentChart.getData().add(series);
        }
        departmentChart.setVisible(!empty);
        departmentEmptyLabel.setVisible(empty);
        departmentEmptyLabel.setManaged(empty);
    }

    private void refreshLowStockAlerts(ReportService reportService) {
        List<Medication> lowStock = reportService.getLowStockMedications();
        lowStockTable.setItems(FXCollections.observableArrayList(lowStock));

        int count = lowStock.size();
        lowStockCountBadge.setText(count + (count == 1 ? " Alert" : " Alerts"));
        boolean hasOutOfStock = lowStock.stream().anyMatch(Medication::isOutOfStock);
        String tone = count == 0 ? "badge-success" : (hasOutOfStock ? "badge-danger" : "badge-warning");
        lowStockCountBadge.getStyleClass().setAll("badge", tone);
    }

    private void refreshRecentActivity(ReportService reportService) {
        List<ActivityLog> logs = reportService.getRecentActivities(RECENT_ACTIVITY_LIMIT);
        recentActivityTable.setItems(FXCollections.observableArrayList(logs));
        activityCountLabel.setText(logs.size() + (logs.size() == 1 ? " recent event" : " recent events"));
    }

    private void configureLowStockTable() {
        lowStockTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        lowStockTable.setPlaceholder(new Label("All medications are adequately stocked."));

        medNameCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                safeText(cellData.getValue().getName())
        ));
        medCategoryCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                safeText(cellData.getValue().getCategory())
        ));
        medStockCol.setCellValueFactory(cellData -> {
            Medication med = cellData.getValue();
            return new ReadOnlyStringWrapper(med.getStockQuantity() + " / " + med.getReorderLevel());
        });
        medStatusCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue()));
        medStatusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Medication med, boolean empty) {
                super.updateItem(med, empty);
                if (empty || med == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    String label = med.isOutOfStock() ? "Out of Stock" : "Low Stock";
                    String style = med.isOutOfStock() ? "stock-out-of-stock" : "stock-low-stock";
                    setGraphic(UiDialogs.createBadge(label, style));
                    setText(null);
                }
            }
        });
    }

    private void configureActivityTable() {
        recentActivityTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        recentActivityTable.setPlaceholder(new Label("No recent system activity recorded yet."));

        activityTimeCol.setCellValueFactory(cellData -> {
            LocalDateTime ts = cellData.getValue().getTimestamp();
            return new ReadOnlyStringWrapper(ts != null ? ts.format(TIMESTAMP_FMT) : "—");
        });
        activityTypeCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getEventType()));
        activityTypeCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(EventType type, boolean empty) {
                super.updateItem(type, empty);
                if (empty || type == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(UiDialogs.createBadge(UiDialogs.formatEnumLabel(type), eventBadgeClass(type)));
                    setText(null);
                }
            }
        });
        activityDescCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                safeText(cellData.getValue().getDescription())
        ));
    }

    private String eventBadgeClass(EventType type) {
        if (type == null) {
            return "badge-muted";
        }
        return switch (type) {
            case PATIENT_REGISTERED -> "badge-teal";
            case APPOINTMENT_BOOKED, APPOINTMENT_UPDATED -> "badge-info";
            case QUEUE_UPDATED, PATIENT_CALLED -> "badge-purple";
            case CONSULTATION_COMPLETED, PAYMENT_RECEIVED -> "badge-success";
            case PRESCRIPTION_DISPENSED -> "badge-teal";
            case LOW_STOCK_ALERT -> "badge-danger";
        };
    }

    private String formatCurrency(double amount) {
        return String.format(Locale.US, "$%,.2f", amount);
    }

    private String safeText(String text) {
        return (text == null || text.isBlank()) ? "—" : text.trim();
    }

    private Window getWindow() {
        Node node = refreshButton != null ? refreshButton : totalPatientsValue;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

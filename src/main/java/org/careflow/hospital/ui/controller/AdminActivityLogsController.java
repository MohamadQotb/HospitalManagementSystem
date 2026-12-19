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
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.ActivityLog;
import org.careflow.hospital.observer.EventType;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Controller for Admin Activity Logs & Reports: displays system audit events newest-first,
 * filterable by {@link EventType} (plus "All") and keyword search, with live Observer updates.
 */
public class AdminActivityLogsController {
    private static final DateTimeFormatter TIMESTAMP_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @FXML private ComboBox<EventType> eventTypeFilterCombo;
    @FXML private TextField searchField;
    @FXML private Button refreshButton;
    @FXML private Label countLabel;

    @FXML private TableView<ActivityLog> activityTable;
    @FXML private TableColumn<ActivityLog, String> timestampCol;
    @FXML private TableColumn<ActivityLog, String> logIdCol;
    @FXML private TableColumn<ActivityLog, EventType> eventTypeCol;
    @FXML private TableColumn<ActivityLog, String> descriptionCol;

    private MainLayoutController mainLayout;
    private HospitalFacade facade;
    private List<ActivityLog> fetchedLogs = new ArrayList<>();

    @FXML
    private void initialize() {
        configureFilters();
        configureTable();
    }

    public void init(MainLayoutController mainLayout) {
        this.mainLayout = Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();

        mainLayout.registerViewListener(event -> Platform.runLater(this::refreshLogs));
        refreshLogs();
    }

    @FXML
    private void handleRefresh() {
        refreshLogs();
    }

    private void refreshLogs() {
        if (facade == null) {
            return;
        }
        try {
            EventType selectedType = eventTypeFilterCombo.getValue();
            List<ActivityLog> logs = (selectedType == null)
                    ? facade.getActivityLogService().getAllActivities()
                    : facade.getActivityLogService().getActivitiesByType(selectedType);
            this.fetchedLogs = new ArrayList<>(logs);
            applySearchFilter();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Activity Logs", e);
        }
    }

    private void applySearchFilter() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<ActivityLog> filtered = fetchedLogs.stream()
                .filter(log -> {
                    if (query.isEmpty()) {
                        return true;
                    }
                    return containsIgnoreCase(log.getId(), query)
                            || containsIgnoreCase(log.getDescription(), query)
                            || containsIgnoreCase(UiDialogs.formatEnumLabel(log.getEventType()), query);
                })
                .toList();

        activityTable.setItems(FXCollections.observableArrayList(filtered));
        if (query.isEmpty()) {
            countLabel.setText(filtered.size() + (filtered.size() == 1 ? " event" : " events"));
        } else {
            countLabel.setText("Showing " + filtered.size() + " of " + fetchedLogs.size()
                    + (fetchedLogs.size() == 1 ? " event" : " events"));
        }
    }

    private void configureFilters() {
        List<EventType> options = new ArrayList<>();
        options.add(null);
        options.addAll(List.of(EventType.values()));
        eventTypeFilterCombo.setItems(FXCollections.observableArrayList(options));
        eventTypeFilterCombo.setValue(null);

        eventTypeFilterCombo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(EventType item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else if (item == null) {
                    setText("All Event Types");
                } else {
                    setText(UiDialogs.formatEnumLabel(item));
                }
            }
        });
        eventTypeFilterCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(EventType item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else if (item == null) {
                    setText("All Event Types");
                } else {
                    setText(UiDialogs.formatEnumLabel(item));
                }
            }
        });

        eventTypeFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> refreshLogs());
        searchField.textProperty().addListener((obs, oldVal, newVal) -> applySearchFilter());
    }

    private void configureTable() {
        activityTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        activityTable.setPlaceholder(new Label("No activity logs found for the selected filter."));

        timestampCol.setCellValueFactory(cellData -> {
            LocalDateTime ts = cellData.getValue().getTimestamp();
            return new ReadOnlyStringWrapper(ts != null ? ts.format(TIMESTAMP_FMT) : "—");
        });

        logIdCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                safeText(cellData.getValue().getId())
        ));

        eventTypeCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(
                cellData.getValue().getEventType()
        ));
        eventTypeCol.setCellFactory(col -> new TableCell<>() {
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

        descriptionCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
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

    private boolean containsIgnoreCase(String value, String queryLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(queryLower);
    }

    private String safeText(String text) {
        return (text == null || text.isBlank()) ? "—" : text.trim();
    }

    private Window getWindow() {
        Node node = activityTable != null ? activityTable : refreshButton;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

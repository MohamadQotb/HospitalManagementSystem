package org.careflow.hospital.ui.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.AppContext;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.observer.HospitalEventListener;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Main application shell providing role-filtered sidebar navigation, top bar session info,
 * centralized FXML view loading, and view-scoped {@link HospitalEventListener} lifecycle management.
 */
public class MainLayoutController {
    private static final String UI_RESOURCE_BASE = "/org/careflow/hospital/ui/";

    public record NavItem(String routeKey,
                          String label,
                          String subtitle,
                          String placeholderSummary,
                          String iconCode) {}

    @FXML
    private VBox navContainer;

    @FXML
    private Label sidebarUserHintLabel;

    @FXML
    private Label pageTitleLabel;

    @FXML
    private Label pageSubtitleLabel;

    @FXML
    private Label userNameLabel;

    @FXML
    private Label roleBadgeLabel;

    @FXML
    private Button logoutButton;

    @FXML
    private StackPane contentContainer;

    private AppContext appContext;
    private User currentUser;
    private Runnable onLogout;
    private DisplayLookup displayLookup;

    private final List<HospitalEventListener> activeViewListeners = new ArrayList<>();
    private final Map<String, NavItem> navItemsByKey = new LinkedHashMap<>();
    private final Map<String, Button> navButtonsByKey = new LinkedHashMap<>();
    private String activeRouteKey;

    public void init(AppContext appContext, User currentUser, Runnable onLogout) {
        this.appContext = Objects.requireNonNull(appContext, "AppContext must not be null.");
        this.currentUser = Objects.requireNonNull(currentUser, "Authenticated user must not be null.");
        this.onLogout = Objects.requireNonNull(onLogout, "onLogout callback must not be null.");
        this.displayLookup = new DisplayLookup(appContext.getFacade());

        populateSessionHeader();
        buildRoleNavigation(currentUser.getRole());

        if (!navItemsByKey.isEmpty()) {
            String defaultRoute = navItemsByKey.keySet().iterator().next();
            navigateTo(defaultRoute);
        }
    }

    /**
     * Loads an FXML view under {@code /org/careflow/hospital/ui/} into the center content container.
     * Any view-scoped event listeners registered by the previous view are automatically unsubscribed first.
     */
    public Object loadView(String fxmlFile, Consumer<Object> initializer) {
        clearViewListeners();

        String resourcePath = resolveResourcePath(fxmlFile);
        URL resourceUrl = MainLayoutController.class.getResource(resourcePath);
        if (resourceUrl == null) {
            UiErrorHandler.showError(
                    getWindow(),
                    "View Not Found",
                    new IllegalStateException("FXML resource could not be located: " + resourcePath)
            );
            return null;
        }

        try {
            FXMLLoader loader = new FXMLLoader(resourceUrl);
            Parent viewRoot = loader.load();
            Object controller = loader.getController();
            if (initializer != null) {
                initializer.accept(controller);
            }
            contentContainer.getChildren().setAll(viewRoot);
            return controller;
        } catch (IOException | RuntimeException e) {
            System.err.println("[CareFlow UI] Failed to load view: " + resourcePath);
            e.printStackTrace();
            UiErrorHandler.showError(getWindow(), "Failed to Load Screen", describeLoadFailure(resourcePath, e));
            return null;
        }
    }

    public Object loadView(String fxmlFile) {
        return loadView(fxmlFile, null);
    }

    public <T> T loadView(String fxmlFile, Class<T> controllerType, Consumer<T> initializer) {
        Object controller = loadView(fxmlFile, rawController -> {
            if (initializer != null && controllerType.isInstance(rawController)) {
                initializer.accept(controllerType.cast(rawController));
            }
        });
        return controllerType.isInstance(controller) ? controllerType.cast(controller) : null;
    }

    /**
     * Registers a view-scoped Observer listener that is automatically unsubscribed
     * whenever the user switches screens, logs out, or closes the window.
     */
    public void registerViewListener(HospitalEventListener listener) {
        if (listener == null || appContext == null) {
            return;
        }
        if (!activeViewListeners.contains(listener)) {
            appContext.getEventPublisher().subscribe(listener);
            activeViewListeners.add(listener);
        }
    }

    public void clearViewListeners() {
        if (appContext == null || activeViewListeners.isEmpty()) {
            activeViewListeners.clear();
            return;
        }
        for (HospitalEventListener listener : activeViewListeners) {
            appContext.getEventPublisher().unsubscribe(listener);
        }
        activeViewListeners.clear();
    }

    public void cleanup() {
        clearViewListeners();
    }

    public void navigateTo(String routeKey) {
        NavItem item = navItemsByKey.get(routeKey);
        if (item == null) {
            return;
        }
        setActiveNavButton(routeKey);
        setPageHeader(item.label(), item.subtitle());
        openRoute(item);
    }

    public void setPageHeader(String title, String subtitle) {
        pageTitleLabel.setText(title != null ? title : "");
        boolean hasSubtitle = subtitle != null && !subtitle.isBlank();
        pageSubtitleLabel.setText(hasSubtitle ? subtitle : "");
        pageSubtitleLabel.setVisible(hasSubtitle);
        pageSubtitleLabel.setManaged(hasSubtitle);
    }

    public AppContext getAppContext() {
        return appContext;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public DisplayLookup getDisplayLookup() {
        return displayLookup;
    }

    public String getActiveRouteKey() {
        return activeRouteKey;
    }

    @FXML
    private void handleLogout() {
        cleanup();
        if (appContext != null) {
            appContext.getFacade().logout();
        }
        if (onLogout != null) {
            onLogout.run();
        }
    }

    /**
     * Route dispatch point: loads implemented role views via {@link #loadView}
     * and falls back to the module shell placeholder for not-yet-implemented screens.
     */
    private void openRoute(NavItem item) {
        if (currentUser != null && currentUser.getRole() == Role.ADMIN) {
            switch (item.routeKey()) {
                case "dashboard" -> {
                    loadView("admin-dashboard.fxml", AdminDashboardController.class, c -> c.init(this));
                    return;
                }
                case "users" -> {
                    loadView("admin-users.fxml", AdminUsersController.class, c -> c.init(this));
                    return;
                }
                case "departments" -> {
                    loadView("admin-departments.fxml", AdminDepartmentsController.class, c -> c.init(this));
                    return;
                }
                case "doctors" -> {
                    loadView("admin-doctors.fxml", AdminDoctorsController.class, c -> c.init(this));
                    return;
                }
                case "patients" -> {
                    loadView("reception-patients.fxml", ReceptionPatientsController.class, c -> c.init(this));
                    return;
                }
                case "appointments" -> {
                    loadView("reception-appointments.fxml", ReceptionAppointmentsController.class, c -> c.init(this));
                    return;
                }
                case "queue" -> {
                    loadView("reception-queue.fxml", ReceptionQueueController.class, c -> c.init(this));
                    return;
                }
                case "pharmacy" -> {
                    loadView("pharmacy-inventory.fxml", PharmacyInventoryController.class, c -> c.init(this));
                    return;
                }
                case "billing" -> {
                    loadView("billing-invoices.fxml", BillingInvoicesController.class, c -> c.init(this));
                    return;
                }
                case "reports-logs" -> {
                    loadView("admin-activity-logs.fxml", AdminActivityLogsController.class, c -> c.init(this));
                    return;
                }
                default -> {
                    // Fall through to placeholder for unknown routes
                }
            }
        }
        if (currentUser != null && currentUser.getRole() == Role.RECEPTIONIST) {
            switch (item.routeKey()) {
                case "patients" -> {
                    loadView("reception-patients.fxml", ReceptionPatientsController.class, c -> c.init(this));
                    return;
                }
                case "appointments" -> {
                    loadView("reception-appointments.fxml", ReceptionAppointmentsController.class, c -> c.init(this));
                    return;
                }
                case "queue" -> {
                    loadView("reception-queue.fxml", ReceptionQueueController.class, c -> c.init(this));
                    return;
                }
                default -> {
                    // Fall through to placeholder for Receptionist dashboard
                }
            }
        }
        if (currentUser != null && currentUser.getRole() == Role.DOCTOR) {
            switch (item.routeKey()) {
                case "doctor-schedule" -> {
                    loadView("doctor-schedule.fxml", DoctorScheduleController.class, c -> c.init(this));
                    return;
                }
                case "consultation" -> {
                    loadView("doctor-consultation.fxml", DoctorConsultationController.class, c -> c.init(this, null));
                    return;
                }
                default -> {
                    // Fall through to placeholder for Doctor dashboard / patient-history
                }
            }
        }
        if (currentUser != null && currentUser.getRole() == Role.PHARMACIST) {
            switch (item.routeKey()) {
                case "dashboard", "prescriptions" -> {
                    loadView("pharmacy-prescriptions.fxml", PharmacyPrescriptionsController.class, c -> c.init(this));
                    return;
                }
                case "inventory" -> {
                    loadView("pharmacy-inventory.fxml", PharmacyInventoryController.class, c -> c.init(this));
                    return;
                }
                default -> {
                    // Fall through to placeholder for unknown routes
                }
            }
        }
        if (currentUser != null && currentUser.getRole() == Role.ACCOUNTANT) {
            switch (item.routeKey()) {
                case "billing" -> {
                    loadView("billing-invoices.fxml", BillingInvoicesController.class, c -> c.init(this));
                    return;
                }
                case "dashboard", "billing-reports" -> {
                    loadView("billing-reports.fxml", BillingReportsController.class, c -> c.init(this));
                    return;
                }
                default -> {
                    // Fall through to placeholder for unknown routes
                }
            }
        }
        showPlaceholderView(item);
    }

    public void openDoctorConsultation(String appointmentId) {
        NavItem item = navItemsByKey.get("consultation");
        if (item != null) {
            setActiveNavButton("consultation");
            setPageHeader(item.label(), item.subtitle());
        }
        loadView("doctor-consultation.fxml", DoctorConsultationController.class,
                c -> c.init(this, appointmentId));
    }

    public void openDoctorSchedule(String successMessage) {
        NavItem item = navItemsByKey.get("doctor-schedule");
        if (item != null) {
            setActiveNavButton("doctor-schedule");
            setPageHeader(item.label(), item.subtitle());
        }
        loadView("doctor-schedule.fxml", DoctorScheduleController.class,
                c -> c.init(this, successMessage));
    }

    private void showPlaceholderView(NavItem item) {
        clearViewListeners();

        VBox card = new VBox(16);
        card.getStyleClass().add("placeholder-card");
        card.setMaxWidth(640);
        card.setAlignment(Pos.TOP_LEFT);

        StackPane iconBox = new StackPane();
        iconBox.getStyleClass().add("placeholder-icon-box");
        Label iconLabel = new Label(item.iconCode());
        iconLabel.getStyleClass().add("placeholder-icon-text");
        iconBox.getChildren().add(iconLabel);

        Label statusPill = UiDialogs.createBadge("MODULE SHELL READY", "badge-teal");
        Label rolePill = UiDialogs.createBadge(
                UiDialogs.formatEnumLabel(currentUser.getRole()) + " View",
                roleBadgeClass(currentUser.getRole())
        );

        HBox badgeRow = new HBox(8, statusPill, rolePill);
        badgeRow.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label(item.label());
        title.getStyleClass().add("page-title");

        Label description = new Label(item.placeholderSummary());
        description.getStyleClass().add("login-subheading");
        description.setWrapText(true);

        Region divider = new Region();
        divider.getStyleClass().add("divider-line");
        divider.setMaxWidth(Double.MAX_VALUE);

        Label routeHint = new Label("Route key: " + item.routeKey()
                + "   •   Signed in as " + displayUserName(currentUser)
                + " (" + currentUser.getUsername() + ")");
        routeHint.getStyleClass().add("muted-text");
        routeHint.setWrapText(true);

        card.getChildren().addAll(iconBox, badgeRow, title, description, divider, routeHint);

        StackPane wrapper = new StackPane(card);
        wrapper.setAlignment(Pos.CENTER);
        contentContainer.getChildren().setAll(wrapper);
    }

    private void populateSessionHeader() {
        String fullName = displayUserName(currentUser);
        userNameLabel.setText(fullName);
        sidebarUserHintLabel.setText("Signed in: " + currentUser.getUsername());

        roleBadgeLabel.setText(UiDialogs.formatEnumLabel(currentUser.getRole()));
        roleBadgeLabel.getStyleClass().setAll("badge", roleBadgeClass(currentUser.getRole()));
    }

    private void buildRoleNavigation(Role role) {
        navContainer.getChildren().clear();
        navItemsByKey.clear();
        navButtonsByKey.clear();

        List<NavItem> items = navItemsForRole(role);
        for (NavItem item : items) {
            navItemsByKey.put(item.routeKey(), item);

            Button button = new Button(item.label());
            button.getStyleClass().add("nav-button");
            button.setMaxWidth(Double.MAX_VALUE);
            button.setOnAction(event -> navigateTo(item.routeKey()));

            navButtonsByKey.put(item.routeKey(), button);
            navContainer.getChildren().add(button);
        }
    }

    private void setActiveNavButton(String routeKey) {
        this.activeRouteKey = routeKey;
        for (Map.Entry<String, Button> entry : navButtonsByKey.entrySet()) {
            Button btn = entry.getValue();
            btn.getStyleClass().remove("nav-button-active");
            if (entry.getKey().equals(routeKey)) {
                btn.getStyleClass().add("nav-button-active");
            }
        }
    }

    private List<NavItem> navItemsForRole(Role role) {
        if (role == null) {
            return List.of();
        }
        return switch (role) {
            case ADMIN -> List.of(
                    new NavItem("dashboard", "Dashboard",
                            "Hospital-wide KPIs, today's schedule, and recent activity",
                            "Real-time operational overview showing today's patients, appointments, live queue, revenue, and system activity.",
                            "DB"),
                    new NavItem("users", "Users & Roles",
                            "Manage staff accounts, roles, and activation status",
                            "Create new staff accounts across all hospital roles, and activate or deactivate existing user accounts.",
                            "US"),
                    new NavItem("departments", "Departments",
                            "Manage hospital departments and staffing overview",
                            "Create, edit, and remove hospital departments while tracking assigned doctors.",
                            "DP"),
                    new NavItem("doctors", "Doctors",
                            "Manage doctor accounts, schedules, shifts, and consultation fees",
                            "Onboard doctors with linked accounts, configure working days, shift hours, slot duration, and fees.",
                            "DR"),
                    new NavItem("patients", "Patients",
                            "Search and review hospital patient records",
                            "Browse, search, register, and update patient demographics, contact details, and allergies.",
                            "PT"),
                    new NavItem("appointments", "Appointments",
                            "Schedule, reschedule, cancel, and track appointment lifecycle",
                            "Manage hospital appointments across departments and doctors with enforced status transitions.",
                            "AP"),
                    new NavItem("queue", "Live Queue",
                            "Monitor check-in tokens, priorities, and queue strategy",
                            "Oversee the waiting queue, priority levels, and live queue ordering strategy (FIFO, Priority, Aging).",
                            "LQ"),
                    new NavItem("pharmacy", "Pharmacy",
                            "Monitor medication inventory and prescription fulfillment",
                            "Review pending prescriptions, low-stock alerts, and pharmacy stock levels.",
                            "RX"),
                    new NavItem("billing", "Billing",
                            "Review invoices, discounts, payments, and balances",
                            "Inspect itemized patient invoices, payment records, and outstanding balances.",
                            "BL"),
                    new NavItem("reports-logs", "Reports & Activity Logs",
                            "Operational reports, revenue charts, and audit trail",
                            "Analyze hospital performance reports and audit real-time Observer activity logs.",
                            "RP")
            );
            case RECEPTIONIST -> List.of(
                    new NavItem("dashboard", "Dashboard",
                            "Today's reception metrics, upcoming appointments, and queue status",
                            "Front-desk summary of today's appointments, check-ins, and active waiting queue.",
                            "DB"),
                    new NavItem("patients", "Patients",
                            "Register, edit, and search patient profiles",
                            "Register new patients, edit contact or allergy information, and search by ID, name, or phone.",
                            "PT"),
                    new NavItem("appointments", "Appointments",
                            "Book, reschedule, cancel, and check in appointments",
                            "Schedule appointments within doctor shift hours, reschedule or cancel bookings, and check in arriving patients.",
                            "AP"),
                    new NavItem("queue", "Live Queue",
                            "Issue tokens, set priorities, call next patient, and handle no-shows",
                            "Manage the live clinic queue with priority levels (Normal, High, Urgent), call next patient, and record no-shows.",
                            "LQ")
            );
            case DOCTOR -> List.of(
                    new NavItem("dashboard", "Dashboard",
                            "Today's clinic overview and active patient queue",
                            "Summary of your scheduled appointments, waiting patients, and completed consultations today.",
                            "DB"),
                    new NavItem("doctor-schedule", "My Schedule",
                            "View daily appointments and start consultations",
                            "Review your daily appointment schedule, inspect appointment states, and begin consultations for checked-in patients.",
                            "SC"),
                    new NavItem("consultation", "Consultation Workspace",
                            "Examine patients, record vitals, request lab tests, and prescribe medications",
                            "Document vital signs, symptoms, diagnosis, clinical notes, lab test orders, and prescriptions to complete visits.",
                            "CW"),
                    new NavItem("patient-history", "Patient Medical History",
                            "Review patient allergies, past visits, and prescriptions",
                            "Search patients to inspect allergies, historical consultations, vitals, lab requests, and prior prescriptions.",
                            "MH")
            );
            case PHARMACIST -> List.of(
                    new NavItem("dashboard", "Dashboard",
                            "Pending prescriptions and pharmacy stock alerts",
                            "Overview of prescriptions awaiting fulfillment and medications at low or zero stock.",
                            "DB"),
                    new NavItem("prescriptions", "Pending Prescriptions",
                            "Review and dispense full, partial, or rejected prescriptions",
                            "Inspect prescribed items against current inventory, dispense full or partial quantities, and update patient invoices.",
                            "RX"),
                    new NavItem("inventory", "Pharmacy Inventory",
                            "Manage medication stock levels, reorder thresholds, and restocking",
                            "Monitor In Stock, Low Stock, and Out of Stock medications and add or restock pharmacy inventory.",
                            "IN")
            );
            case ACCOUNTANT -> List.of(
                    new NavItem("dashboard", "Dashboard",
                            "Daily collections, invoice status summary, and revenue overview",
                            "Financial snapshot of total revenue, collected payments, and unpaid or partially paid invoices.",
                            "DB"),
                    new NavItem("billing", "Invoices & Payments",
                            "Review itemized invoices, apply discounts, and record payments",
                            "View consultation, lab, and medication line items, apply discounts, and record full or partial payments.",
                            "BL"),
                    new NavItem("billing-reports", "Billing Reports",
                            "Revenue breakdown, outstanding balances, and payment history",
                            "Review billing summaries, payment history, and hospital financial reports.",
                            "RP")
            );
        };
    }

    private String roleBadgeClass(Role role) {
        if (role == null) {
            return "badge-muted";
        }
        return switch (role) {
            case ADMIN -> "role-admin";
            case RECEPTIONIST -> "role-receptionist";
            case DOCTOR -> "role-doctor";
            case PHARMACIST -> "role-pharmacist";
            case ACCOUNTANT -> "role-accountant";
        };
    }

    private String displayUserName(User user) {
        if (user.getFullName() != null && !user.getFullName().isBlank()) {
            return user.getFullName().trim();
        }
        return user.getUsername() != null ? user.getUsername().trim() : "Staff Member";
    }

    private String resolveResourcePath(String fxmlFile) {
        if (fxmlFile == null || fxmlFile.isBlank()) {
            return "";
        }
        String trimmed = fxmlFile.trim();
        return trimmed.startsWith("/") ? trimmed : UI_RESOURCE_BASE + trimmed;
    }

    private Throwable describeLoadFailure(String resourcePath, Throwable error) {
        if (error == null) {
            return new IllegalStateException("Unknown error while loading " + resourcePath);
        }
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        if (root instanceof org.careflow.hospital.exception.HospitalException) {
            return root;
        }
        String primaryMsg = error.getMessage() != null ? error.getMessage().trim() : "";
        String rootMsg = root.getMessage() != null ? root.getMessage().trim() : root.getClass().getSimpleName();
        StringBuilder details = new StringBuilder("Failed to load ").append(resourcePath);
        if (!primaryMsg.isBlank()) {
            details.append("\n").append(primaryMsg);
        }
        if (root != error && !rootMsg.isBlank() && !primaryMsg.contains(rootMsg)) {
            details.append("\nCause (").append(root.getClass().getSimpleName()).append("): ").append(rootMsg);
        }
        return new IllegalStateException(details.toString(), error);
    }

    private Window getWindow() {
        Node node = contentContainer != null ? contentContainer : pageTitleLabel;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

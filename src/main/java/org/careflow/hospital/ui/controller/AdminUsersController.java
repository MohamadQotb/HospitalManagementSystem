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
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Controller for Admin User & Role Management: list, filter, create accounts,
 * and activate or deactivate staff users.
 */
public class AdminUsersController {
    private static final String STATUS_ALL = "All Statuses";
    private static final String STATUS_ACTIVE = "Active";
    private static final String STATUS_INACTIVE = "Inactive";

    @FXML private TextField searchField;
    @FXML private ComboBox<Role> roleFilterCombo;
    @FXML private ComboBox<String> statusFilterCombo;
    @FXML private Button refreshButton;
    @FXML private Button addUserButton;
    @FXML private Label statusBannerLabel;
    @FXML private Label countLabel;
    @FXML private Button toggleSelectedButton;

    @FXML private TableView<User> usersTable;
    @FXML private TableColumn<User, String> idCol;
    @FXML private TableColumn<User, String> fullNameCol;
    @FXML private TableColumn<User, String> usernameCol;
    @FXML private TableColumn<User, Role> roleCol;
    @FXML private TableColumn<User, Boolean> statusCol;
    @FXML private TableColumn<User, User> actionCol;

    private MainLayoutController mainLayout;
    private HospitalFacade facade;
    private DisplayLookup displayLookup;
    private List<User> allUsers = new ArrayList<>();
    private Map<String, String> userNameMap = new HashMap<>();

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
        refreshUsers();
    }

    @FXML
    private void handleRefresh() {
        UiDialogs.clearBanner(statusBannerLabel);
        refreshUsers();
    }

    @FXML
    private void handleCreateUser() {
        if (facade == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        Dialog<User> dialog = new Dialog<>();
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.setTitle("Create Staff Account");
        dialog.setHeaderText("Add a new hospital user account");
        UiDialogs.applyStylesheet(dialog.getDialogPane());

        ButtonType createBtnType = new ButtonType("Create User", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, createBtnType);

        Label errorBanner = new Label();
        errorBanner.setWrapText(true);
        errorBanner.setMaxWidth(Double.MAX_VALUE);
        UiDialogs.clearBanner(errorBanner);

        TextField fullNameField = new TextField();
        fullNameField.setPromptText("e.g. Sarah Ahmed");

        TextField usernameField = new TextField();
        usernameField.setPromptText("e.g. sarah.rec");

        TextField passwordField = new TextField();
        passwordField.setPromptText("Plain-text password");

        List<Role> creatableRoles = Arrays.stream(Role.values())
                .filter(role -> role != Role.DOCTOR)
                .toList();
        ComboBox<Role> roleCombo = new ComboBox<>(FXCollections.observableArrayList(creatableRoles));
        roleCombo.setMaxWidth(Double.MAX_VALUE);
        roleCombo.setPromptText("Select role");
        roleCombo.setValue(Role.RECEPTIONIST);
        configureRoleComboCellFactory(roleCombo, false);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(8, 4, 4, 4));
        grid.setPrefWidth(420);

        addFormRow(grid, 0, "Full Name *", fullNameField);
        addFormRow(grid, 1, "Username *", usernameField);
        addFormRow(grid, 2, "Password *", passwordField);
        addFormRow(grid, 3, "Role *", roleCombo);

        Label hint = new Label("To create a Doctor account with a linked profile and schedule, use the Doctors screen. Passwords are stored in plain text per project convention.");
        hint.getStyleClass().add("muted-text");
        hint.setWrapText(true);

        VBox content = new VBox(12, errorBanner, grid, hint);
        content.setPadding(new Insets(10, 12, 6, 12));
        dialog.getDialogPane().setContent(content);

        Node createButton = dialog.getDialogPane().lookupButton(createBtnType);
        if (createButton instanceof Button btn) {
            btn.getStyleClass().add("btn-primary");
        }
        Node cancelButton = dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (cancelButton instanceof Button btn) {
            btn.getStyleClass().add("btn-secondary");
        }

        final User[] createdHolder = new User[1];
        createButton.addEventFilter(ActionEvent.ACTION, event -> {
            UiDialogs.clearBanner(errorBanner);
            UiDialogs.markFieldError(fullNameField, false);
            UiDialogs.markFieldError(usernameField, false);
            UiDialogs.markFieldError(passwordField, false);
            UiDialogs.markFieldError(roleCombo, false);

            if (!UiDialogs.validateRequiredField(fullNameField, "Full Name", errorBanner)
                    || !UiDialogs.validateRequiredField(usernameField, "Username", errorBanner)
                    || !UiDialogs.validateRequiredField(passwordField, "Password", errorBanner)) {
                event.consume();
                return;
            }
            if (roleCombo.getValue() == null) {
                UiDialogs.markFieldError(roleCombo, true);
                UiDialogs.showErrorBanner(errorBanner, "Role is required.");
                event.consume();
                return;
            }

            try {
                User newUser = new User(
                        null,
                        usernameField.getText().trim(),
                        passwordField.getText(),
                        fullNameField.getText().trim(),
                        roleCombo.getValue()
                );
                createdHolder[0] = facade.getAuthService().createUser(newUser);
            } catch (RuntimeException ex) {
                UiErrorHandler.showInlineError(errorBanner, ex);
                event.consume();
            }
        });

        dialog.setResultConverter(buttonType -> buttonType == createBtnType ? createdHolder[0] : null);

        Optional<User> result = dialog.showAndWait();
        if (result.isPresent() && result.get() != null) {
            User created = result.get();
            refreshUsers();
            UiDialogs.showSuccessBanner(
                    statusBannerLabel,
                    "Created user " + created.getFullName() + " (" + created.getUsername() + ") as "
                            + UiDialogs.formatEnumLabel(created.getRole()) + "."
            );
        }
    }

    @FXML
    private void handleToggleSelected() {
        User selected = usersTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            toggleUserStatus(selected);
        }
    }

    private void toggleUserStatus(User user) {
        if (facade == null || user == null) {
            return;
        }
        UiDialogs.clearBanner(statusBannerLabel);

        boolean currentlyActive = user.isActive();
        String userLabel = displayLookup != null ? displayLookup.userName(user.getId()) : user.getFullName();

        if (currentlyActive && !isCurrentUser(user)) {
            boolean confirmed = UiDialogs.confirmDestructive(
                    getWindow(),
                    "Deactivate User",
                    "Deactivate " + userLabel + "?",
                    "Deactivated users will no longer be able to sign in until reactivated.",
                    "Deactivate"
            );
            if (!confirmed) {
                return;
            }
        }

        try {
            if (currentlyActive) {
                facade.getAuthService().deactivateUser(user.getId());
                UiDialogs.showSuccessBanner(statusBannerLabel, "Deactivated account for " + userLabel + ".");
            } else {
                facade.getAuthService().activateUser(user.getId());
                UiDialogs.showSuccessBanner(statusBannerLabel, "Activated account for " + userLabel + ".");
            }
            refreshUsers();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), currentlyActive ? "Unable to Deactivate User" : "Unable to Activate User", e);
        }
    }

    private void refreshUsers() {
        if (facade == null) {
            return;
        }
        try {
            List<User> fetched = new ArrayList<>(facade.getAuthService().getAllUsers());
            fetched.sort(Comparator.comparing(User::getId, Comparator.nullsLast(String::compareToIgnoreCase)));
            this.allUsers = fetched;
            this.userNameMap = displayLookup != null ? displayLookup.userNameMap() : Map.of();
            applyFilters();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Users", e);
        }
    }

    private void applyFilters() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        Role selectedRole = roleFilterCombo.getValue();
        String selectedStatus = statusFilterCombo.getValue();

        List<User> filtered = allUsers.stream()
                .filter(user -> {
                    if (selectedRole != null && user.getRole() != selectedRole) {
                        return false;
                    }
                    if (STATUS_ACTIVE.equals(selectedStatus) && !user.isActive()) {
                        return false;
                    }
                    if (STATUS_INACTIVE.equals(selectedStatus) && user.isActive()) {
                        return false;
                    }
                    if (query.isEmpty()) {
                        return true;
                    }
                    return containsIgnoreCase(user.getId(), query)
                            || containsIgnoreCase(user.getFullName(), query)
                            || containsIgnoreCase(user.getUsername(), query)
                            || containsIgnoreCase(UiDialogs.formatEnumLabel(user.getRole()), query);
                })
                .toList();

        User previousSelection = usersTable.getSelectionModel().getSelectedItem();
        String previousSelectedId = previousSelection != null ? previousSelection.getId() : null;

        usersTable.setItems(FXCollections.observableArrayList(filtered));
        if (previousSelectedId != null) {
            filtered.stream()
                    .filter(u -> previousSelectedId.equals(u.getId()))
                    .findFirst()
                    .ifPresent(u -> usersTable.getSelectionModel().select(u));
        }
        usersTable.refresh();

        countLabel.setText("Showing " + filtered.size() + " of " + allUsers.size()
                + (allUsers.size() == 1 ? " user" : " users"));
        updateSelectionButton(usersTable.getSelectionModel().getSelectedItem());
    }

    private void configureFilters() {
        List<Role> roleOptions = new ArrayList<>();
        roleOptions.add(null);
        roleOptions.addAll(List.of(Role.values()));
        roleFilterCombo.setItems(FXCollections.observableArrayList(roleOptions));
        roleFilterCombo.setValue(null);
        configureRoleComboCellFactory(roleFilterCombo, true);

        statusFilterCombo.setItems(FXCollections.observableArrayList(STATUS_ALL, STATUS_ACTIVE, STATUS_INACTIVE));
        statusFilterCombo.setValue(STATUS_ALL);

        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        roleFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        statusFilterCombo.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
    }

    private void configureTable() {
        usersTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        usersTable.setPlaceholder(new Label("No staff accounts match the current filters."));

        idCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getId())));

        fullNameCol.setCellValueFactory(cellData -> {
            User user = cellData.getValue();
            String baseName = userNameMap.getOrDefault(
                    user.getId(),
                    displayLookup != null ? displayLookup.userName(user.getId()) : safeText(user.getFullName())
            );
            String display = isCurrentUser(user) ? baseName + " (You)" : baseName;
            return new ReadOnlyStringWrapper(display);
        });

        usernameCol.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(safeText(cellData.getValue().getUsername())));

        roleCol.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getRole()));
        roleCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Role role, boolean empty) {
                super.updateItem(role, empty);
                if (empty || role == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(UiDialogs.createBadge(UiDialogs.formatEnumLabel(role), roleBadgeClass(role)));
                    setText(null);
                }
            }
        });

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
            private final Button toggleBtn = new Button();

            {
                toggleBtn.setOnAction(event -> {
                    User item = getItem();
                    if (item != null) {
                        toggleUserStatus(item);
                    }
                });
            }

            @Override
            protected void updateItem(User user, boolean empty) {
                super.updateItem(user, empty);
                if (empty || user == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    if (user.isActive()) {
                        toggleBtn.setText("Deactivate");
                        toggleBtn.getStyleClass().setAll("button", "btn-danger-outline", "btn-sm");
                    } else {
                        toggleBtn.setText("Activate");
                        toggleBtn.getStyleClass().setAll("button", "btn-secondary", "btn-sm");
                    }
                    setGraphic(toggleBtn);
                    setText(null);
                }
            }
        });

        usersTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) ->
                updateSelectionButton(newVal));
    }

    private void updateSelectionButton(User selected) {
        if (selected == null) {
            toggleSelectedButton.setDisable(true);
            toggleSelectedButton.setText("Deactivate Selected");
            toggleSelectedButton.getStyleClass().setAll("button", "btn-secondary", "btn-sm");
            return;
        }
        toggleSelectedButton.setDisable(false);
        if (selected.isActive()) {
            toggleSelectedButton.setText("Deactivate Selected");
            toggleSelectedButton.getStyleClass().setAll("button", "btn-danger-outline", "btn-sm");
        } else {
            toggleSelectedButton.setText("Activate Selected");
            toggleSelectedButton.getStyleClass().setAll("button", "btn-primary", "btn-sm");
        }
    }

    private void configureRoleComboCellFactory(ComboBox<Role> combo, boolean includeAllOption) {
        combo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Role item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else if (item == null) {
                    setText(includeAllOption ? "All Roles" : "");
                } else {
                    setText(UiDialogs.formatEnumLabel(item));
                }
            }
        });
        combo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Role item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else if (item == null) {
                    setText(includeAllOption ? "All Roles" : "Select role");
                } else {
                    setText(UiDialogs.formatEnumLabel(item));
                }
            }
        });
    }

    private void addFormRow(GridPane grid, int row, String labelText, Node field) {
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");
        label.setMinWidth(105);
        GridPane.setHgrow(field, Priority.ALWAYS);
        grid.add(label, 0, row);
        grid.add(field, 1, row);
    }

    private boolean isCurrentUser(User user) {
        if (user == null || mainLayout == null || mainLayout.getCurrentUser() == null) {
            return false;
        }
        return Objects.equals(user.getId(), mainLayout.getCurrentUser().getId());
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

    private boolean containsIgnoreCase(String value, String queryLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(queryLower);
    }

    private String safeText(String text) {
        return (text == null || text.isBlank()) ? "—" : text.trim();
    }

    private Window getWindow() {
        Node node = usersTable != null ? usersTable : addUserButton;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}

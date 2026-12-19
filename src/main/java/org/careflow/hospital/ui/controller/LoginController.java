package org.careflow.hospital.ui.controller;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.careflow.hospital.AppContext;
import org.careflow.hospital.exception.HospitalException;
import org.careflow.hospital.model.User;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Controller for the CareFlow staff login screen.
 */
public class LoginController {

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private Label errorBannerLabel;

    @FXML
    private Button loginButton;

    private AppContext appContext;
    private Consumer<User> onLoginSuccess;

    @FXML
    private void initialize() {
        UiErrorHandler.clearInlineError(errorBannerLabel);

        usernameField.textProperty().addListener((obs, oldVal, newVal) -> {
            UiDialogs.markFieldError(usernameField, false);
            UiErrorHandler.clearInlineError(errorBannerLabel);
        });
        passwordField.textProperty().addListener((obs, oldVal, newVal) -> {
            UiDialogs.markFieldError(passwordField, false);
            UiErrorHandler.clearInlineError(errorBannerLabel);
        });

        Platform.runLater(() -> usernameField.requestFocus());
    }

    public void init(AppContext appContext, Consumer<User> onLoginSuccess) {
        this.appContext = Objects.requireNonNull(appContext, "AppContext must not be null.");
        this.onLoginSuccess = Objects.requireNonNull(onLoginSuccess, "onLoginSuccess callback must not be null.");
    }

    @FXML
    private void handleLogin() {
        UiErrorHandler.clearInlineError(errorBannerLabel);
        UiDialogs.markFieldError(usernameField, false);
        UiDialogs.markFieldError(passwordField, false);

        if (appContext == null || onLoginSuccess == null) {
            UiErrorHandler.showInlineError(errorBannerLabel, "Application context is not initialized.");
            return;
        }

        if (!UiDialogs.validateRequiredField(usernameField, "Username", errorBannerLabel)) {
            return;
        }
        if (!UiDialogs.validateRequiredField(passwordField, "Password", errorBannerLabel)) {
            return;
        }

        String username = usernameField.getText().trim();
        String password = passwordField.getText();

        try {
            User authenticatedUser = appContext.getFacade().login(username, password);
            passwordField.clear();
            onLoginSuccess.accept(authenticatedUser);
        } catch (HospitalException e) {
            UiErrorHandler.showInlineError(errorBannerLabel, e);
            passwordField.selectAll();
            passwordField.requestFocus();
        } catch (RuntimeException e) {
            UiErrorHandler.showInlineError(errorBannerLabel, e);
        }
    }
}

package org.careflow.hospital.ui.util;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.stage.Window;
import org.careflow.hospital.exception.DataPersistenceException;
import org.careflow.hospital.exception.HospitalException;
import org.careflow.hospital.exception.InsufficientStockException;
import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.exception.InvalidStateTransitionException;
import org.careflow.hospital.exception.UnauthorizedAccessException;

/**
 * Centralizes exception-to-UI mapping so domain and unexpected errors are shown
 * as clean, user-friendly alerts or inline messages.
 */
public final class UiErrorHandler {

    private record ErrorDescriptor(Alert.AlertType alertType, String title, String header, String message) {}

    private UiErrorHandler() {}

    public static void showError(Throwable error) {
        showError(null, null, error);
    }

    public static void showError(Window owner, Throwable error) {
        showError(owner, null, error);
    }

    public static void showError(Window owner, String customHeader, Throwable error) {
        ErrorDescriptor descriptor = describe(error);
        String header = (customHeader != null && !customHeader.isBlank()) ? customHeader : descriptor.header();

        Runnable displayTask = () -> {
            Alert alert = new Alert(descriptor.alertType());
            if (owner != null) {
                alert.initOwner(owner);
            }
            alert.setTitle(descriptor.title());
            alert.setHeaderText(header);
            alert.setContentText(descriptor.message());
            UiDialogs.applyStylesheet(alert.getDialogPane());
            alert.showAndWait();
        };

        if (Platform.isFxApplicationThread()) {
            displayTask.run();
        } else {
            Platform.runLater(displayTask);
        }
    }

    public static String formatMessage(Throwable error) {
        return describe(error).message();
    }

    public static void showInlineError(Label errorLabel, Throwable error) {
        showInlineError(errorLabel, formatMessage(error));
    }

    public static void showInlineError(Label errorLabel, String message) {
        if (errorLabel == null) {
            return;
        }
        String text = (message == null || message.isBlank())
                ? "An error occurred. Please check your input and try again."
                : message.trim();
        UiDialogs.showErrorBanner(errorLabel, text);
    }

    public static void clearInlineError(Label errorLabel) {
        UiDialogs.clearBanner(errorLabel);
    }

    private static ErrorDescriptor describe(Throwable error) {
        Throwable root = unwrap(error);

        if (root instanceof UnauthorizedAccessException) {
            return new ErrorDescriptor(
                    Alert.AlertType.WARNING,
                    "Access Denied",
                    "Permission Required",
                    safeMessage(root, "You do not have permission to perform this action.")
            );
        }
        if (root instanceof InvalidStateTransitionException) {
            return new ErrorDescriptor(
                    Alert.AlertType.WARNING,
                    "Invalid Workflow Step",
                    "Action Not Allowed in Current State",
                    safeMessage(root, "This item cannot be moved to the requested state.")
            );
        }
        if (root instanceof InsufficientStockException) {
            return new ErrorDescriptor(
                    Alert.AlertType.WARNING,
                    "Insufficient Stock",
                    "Pharmacy Stock Limit Reached",
                    safeMessage(root, "There is not enough medication stock to complete this request.")
            );
        }
        if (root instanceof InvalidOperationException) {
            return new ErrorDescriptor(
                    Alert.AlertType.WARNING,
                    "Action Not Completed",
                    "Validation or Business Rule Error",
                    safeMessage(root, "Please verify the entered details and try again.")
            );
        }
        if (root instanceof DataPersistenceException) {
            return new ErrorDescriptor(
                    Alert.AlertType.ERROR,
                    "Storage Error",
                    "Unable to Save or Load Data",
                    safeMessage(root, "A file storage error occurred while accessing hospital records.")
            );
        }
        if (root instanceof HospitalException) {
            return new ErrorDescriptor(
                    Alert.AlertType.ERROR,
                    "Hospital System Error",
                    "Operation Failed",
                    safeMessage(root, "The hospital system could not complete the requested operation.")
            );
        }

        return new ErrorDescriptor(
                Alert.AlertType.ERROR,
                "Unexpected Error",
                "Something Went Wrong",
                safeMessage(root, "An unexpected error occurred. Please try again.")
        );
    }

    private static Throwable unwrap(Throwable error) {
        if (error == null) {
            return null;
        }
        Throwable current = error;
        while (current.getCause() != null
                && !(current instanceof HospitalException)
                && current.getCause() instanceof HospitalException) {
            current = current.getCause();
        }
        return current;
    }

    private static String safeMessage(Throwable error, String fallback) {
        if (error == null || error.getMessage() == null || error.getMessage().isBlank()) {
            return fallback;
        }
        return error.getMessage().trim();
    }
}

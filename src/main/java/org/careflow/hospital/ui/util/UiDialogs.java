package org.careflow.hospital.ui.util;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.stage.Window;

import java.net.URL;
import java.util.List;
import java.util.Optional;

/**
 * Shared dialogs, confirmation prompts, inline banners, validation helpers,
 * and badge styling helpers for JavaFX screens.
 */
public final class UiDialogs {
    public static final String STYLESHEET_PATH = "/org/careflow/hospital/ui/styles.css";

    private static final List<String> BANNER_CLASSES = List.of(
            "banner-error", "banner-success", "banner-warning", "banner-info"
    );

    private UiDialogs() {}

    public static void applyStylesheet(DialogPane dialogPane) {
        if (dialogPane == null) {
            return;
        }
        URL url = UiDialogs.class.getResource(STYLESHEET_PATH);
        if (url != null) {
            String externalForm = url.toExternalForm();
            if (!dialogPane.getStylesheets().contains(externalForm)) {
                dialogPane.getStylesheets().add(externalForm);
            }
        }
    }

    public static boolean confirm(Window owner, String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        applyStylesheet(alert.getDialogPane());

        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }

    public static boolean confirmDestructive(Window owner,
                                             String title,
                                             String header,
                                             String content,
                                             String confirmActionLabel) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);

        ButtonType confirmType = new ButtonType(
                (confirmActionLabel == null || confirmActionLabel.isBlank()) ? "Confirm" : confirmActionLabel,
                ButtonBar.ButtonData.OK_DONE
        );
        ButtonType cancelType = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(cancelType, confirmType);
        applyStylesheet(alert.getDialogPane());

        Node confirmBtn = alert.getDialogPane().lookupButton(confirmType);
        if (confirmBtn instanceof Button button) {
            button.getStyleClass().add("btn-danger");
            button.setDefaultButton(false);
        }
        Node cancelBtn = alert.getDialogPane().lookupButton(cancelType);
        if (cancelBtn instanceof Button button) {
            button.getStyleClass().add("btn-secondary");
            button.setDefaultButton(true);
        }

        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == confirmType;
    }

    public static void showInfo(Window owner, String title, String message) {
        showAlert(owner, Alert.AlertType.INFORMATION, title, null, message);
    }

    public static void showSuccess(Window owner, String title, String message) {
        showAlert(owner, Alert.AlertType.INFORMATION, title, "Completed Successfully", message);
    }

    public static void showWarning(Window owner, String title, String message) {
        showAlert(owner, Alert.AlertType.WARNING, title, null, message);
    }

    private static void showAlert(Window owner,
                                  Alert.AlertType type,
                                  String title,
                                  String header,
                                  String message) {
        Alert alert = new Alert(type);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(message);
        applyStylesheet(alert.getDialogPane());
        alert.showAndWait();
    }

    public static void showErrorBanner(Label banner, String message) {
        showBanner(banner, message, "banner-error");
    }

    public static void showSuccessBanner(Label banner, String message) {
        showBanner(banner, message, "banner-success");
    }

    public static void showWarningBanner(Label banner, String message) {
        showBanner(banner, message, "banner-warning");
    }

    public static void showInfoBanner(Label banner, String message) {
        showBanner(banner, message, "banner-info");
    }

    public static void clearBanner(Label banner) {
        if (banner == null) {
            return;
        }
        banner.setText("");
        banner.setVisible(false);
        banner.setManaged(false);
        banner.getStyleClass().removeAll(BANNER_CLASSES);
    }

    private static void showBanner(Label banner, String message, String styleClass) {
        if (banner == null) {
            return;
        }
        banner.getStyleClass().removeAll(BANNER_CLASSES);
        banner.getStyleClass().add(styleClass);
        banner.setText(message != null ? message.trim() : "");
        banner.setVisible(true);
        banner.setManaged(true);
    }

    public static boolean validateRequiredField(TextInputControl field, String fieldName, Label errorBanner) {
        if (field == null) {
            return false;
        }
        String text = field.getText();
        if (text == null || text.isBlank()) {
            markFieldError(field, true);
            showErrorBanner(errorBanner, fieldName + " is required.");
            field.requestFocus();
            return false;
        }
        markFieldError(field, false);
        return true;
    }

    public static void markFieldError(Node node, boolean hasError) {
        if (node == null) {
            return;
        }
        node.getStyleClass().remove("input-error");
        if (hasError) {
            node.getStyleClass().add("input-error");
        }
    }

    public static Label createBadge(String text, String toneStyleClass) {
        Label badge = new Label(text != null ? text : "");
        badge.getStyleClass().add("badge");
        if (toneStyleClass != null && !toneStyleClass.isBlank()) {
            badge.getStyleClass().add(toneStyleClass);
        }
        return badge;
    }

    public static String formatEnumLabel(Enum<?> value) {
        if (value == null) {
            return "—";
        }
        String[] parts = value.name().toLowerCase().split("_");
        StringBuilder formatted = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) {
                continue;
            }
            if (formatted.length() > 0) {
                formatted.append(' ');
            }
            formatted.append(Character.toUpperCase(parts[i].charAt(0)))
                    .append(parts[i].substring(1));
        }
        return formatted.toString();
    }
}

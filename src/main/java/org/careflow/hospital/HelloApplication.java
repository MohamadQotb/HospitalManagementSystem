package org.careflow.hospital;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.careflow.hospital.model.User;
import org.careflow.hospital.ui.controller.LoginController;
import org.careflow.hospital.ui.controller.MainLayoutController;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.io.IOException;
import java.net.URL;

/**
 * JavaFX application entry point for CareFlow Hospital Management System.
 */
public class HelloApplication extends Application {
    private static final String APP_TITLE = "CareFlow Hospital — Management System";
    private static final String LOGIN_FXML = "/org/careflow/hospital/ui/login-view.fxml";
    private static final String MAIN_LAYOUT_FXML = "/org/careflow/hospital/ui/main-layout.fxml";

    private static final double INITIAL_WIDTH = 1280;
    private static final double INITIAL_HEIGHT = 720;
    private static final double MIN_WIDTH = 1024;
    private static final double MIN_HEIGHT = 640;

    private AppContext appContext;
    private Stage primaryStage;
    private Scene mainScene;
    private MainLayoutController activeMainController;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        this.appContext = AppContext.create();

        stage.setTitle(APP_TITLE);
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        stage.setOnCloseRequest(event -> cleanupActiveShell());

        showLoginView();
        stage.show();
    }

    @Override
    public void stop() {
        cleanupActiveShell();
    }

    private void showLoginView() {
        cleanupActiveShell();
        try {
            FXMLLoader loader = createLoader(LOGIN_FXML);
            Parent root = loader.load();
            LoginController controller = loader.getController();
            controller.init(appContext, this::showMainLayout);

            setSceneRoot(root);
            primaryStage.setTitle(APP_TITLE + " — Sign In");
        } catch (IOException | RuntimeException e) {
            UiErrorHandler.showError(primaryStage, "Unable to Load Login Screen", e);
        }
    }

    private void showMainLayout(User authenticatedUser) {
        cleanupActiveShell();
        try {
            FXMLLoader loader = createLoader(MAIN_LAYOUT_FXML);
            Parent root = loader.load();
            MainLayoutController controller = loader.getController();
            controller.init(appContext, authenticatedUser, this::showLoginView);
            this.activeMainController = controller;

            setSceneRoot(root);
            primaryStage.setTitle(APP_TITLE);
        } catch (IOException | RuntimeException e) {
            UiErrorHandler.showError(primaryStage, "Unable to Load Main Workspace", e);
        }
    }

    private void setSceneRoot(Parent root) {
        if (mainScene == null) {
            mainScene = new Scene(root, INITIAL_WIDTH, INITIAL_HEIGHT);
            URL stylesheet = HelloApplication.class.getResource(UiDialogs.STYLESHEET_PATH);
            if (stylesheet != null) {
                mainScene.getStylesheets().add(stylesheet.toExternalForm());
            }
            primaryStage.setScene(mainScene);
        } else {
            mainScene.setRoot(root);
        }
    }

    private FXMLLoader createLoader(String resourcePath) {
        URL url = HelloApplication.class.getResource(resourcePath);
        if (url == null) {
            throw new IllegalStateException("FXML resource not found: " + resourcePath);
        }
        return new FXMLLoader(url);
    }

    private void cleanupActiveShell() {
        if (activeMainController != null) {
            activeMainController.cleanup();
            activeMainController = null;
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}

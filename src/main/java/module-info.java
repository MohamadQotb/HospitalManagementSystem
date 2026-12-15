module org.careflow.hospital {
    requires javafx.controls;
    requires javafx.fxml;
    requires com.google.gson;

    opens org.careflow.hospital to javafx.fxml;
    opens org.careflow.hospital.model to com.google.gson;
    opens org.careflow.hospital.observer to com.google.gson;

    exports org.careflow.hospital;
    exports org.careflow.hospital.model;
    exports org.careflow.hospital.exception;
    exports org.careflow.hospital.repository;
    exports org.careflow.hospital.observer;
    exports org.careflow.hospital.util;
}
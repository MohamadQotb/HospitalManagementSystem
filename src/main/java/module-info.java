module org.careflow.hospital {
    requires javafx.controls;
    requires javafx.fxml;
    requires com.google.gson;

    opens org.careflow.hospital to javafx.fxml;
    opens org.careflow.hospital.ui.controller to javafx.fxml;
    opens org.careflow.hospital.model to com.google.gson;
    opens org.careflow.hospital.observer to com.google.gson;

    exports org.careflow.hospital;
    exports org.careflow.hospital.ui.controller;
    exports org.careflow.hospital.ui.util;
    exports org.careflow.hospital.model;
    exports org.careflow.hospital.exception;
    exports org.careflow.hospital.repository;
    exports org.careflow.hospital.observer;
    exports org.careflow.hospital.util;
    exports org.careflow.hospital.facade;
    exports org.careflow.hospital.service.auth;
    exports org.careflow.hospital.service.reception;
    exports org.careflow.hospital.service.reception.state;
    exports org.careflow.hospital.service.reception.strategy;
    exports org.careflow.hospital.service.clinical;
    exports org.careflow.hospital.service.finance;
    exports org.careflow.hospital.service.finance.command;
    exports org.careflow.hospital.service.finance.decorator;
}
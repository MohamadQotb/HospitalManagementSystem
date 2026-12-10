module org.coreflow.hospital {
    requires javafx.controls;
    requires javafx.fxml;


    opens org.coreflow.hospital to javafx.fxml;
    exports org.coreflow.hospital;
}


//lllllllllllllllllllllllllllllllllllllllllll
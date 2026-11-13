module com.nexus {
    requires javafx.base;
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.graphics;

    requires com.calendarfx.view;
    requires org.controlsfx.controls;
    requires ical4j.core;
    requires org.xerial.sqlitejdbc;
    requires org.slf4j;
    requires java.sql;

    opens com.nexus to javafx.graphics;
    opens com.nexus.ui to javafx.fxml;
    opens com.nexus.ui.dialog to javafx.fxml;

    exports com.nexus;
}

module com.workshop {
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

    opens com.workshop to javafx.graphics;
    opens com.workshop.ui to javafx.fxml;
    opens com.workshop.ui.dialog to javafx.fxml;

    exports com.workshop;
    exports com.workshop.sync;
}

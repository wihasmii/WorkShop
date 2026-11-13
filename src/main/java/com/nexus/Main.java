package com.nexus;

import com.nexus.db.DatabaseManager;
import com.nexus.db.EventDAO;
import com.nexus.db.ProjectDAO;
import com.nexus.db.SlotDAO;
import com.nexus.db.TaskDAO;
import com.nexus.service.ProjectService;
import com.nexus.service.RecurrenceService;
import com.nexus.service.ScheduleService;
import com.nexus.service.TaskService;
import com.nexus.ui.DailyTabController;
import com.nexus.ui.MainController;
import com.nexus.ui.ScheduleTabController;
import com.nexus.ui.ProjectsTabController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.Objects;

public class Main extends Application {

    @Override
    public void init() throws Exception {
        DatabaseManager.initializeSchema();
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        SlotDAO slotDAO = new SlotDAO();
        EventDAO eventDAO = new EventDAO();
        TaskDAO taskDAO = new TaskDAO();
        RecurrenceService recurrenceService = new RecurrenceService(taskDAO, eventDAO);
        TaskService taskService = new TaskService(taskDAO, recurrenceService);
        ProjectService projectService = new ProjectService(new ProjectDAO(), taskDAO, eventDAO);
        ScheduleService scheduleService = new ScheduleService(slotDAO, eventDAO, taskDAO, taskService);

        FXMLLoader loader =
                new FXMLLoader(Objects.requireNonNull(Main.class.getResource("/com/nexus/fxml/main.fxml")));
        loader.setControllerFactory(
                type -> {
                    if (type == MainController.class) {
                        return new MainController(scheduleService, taskService);
                    }
                    if (type == DailyTabController.class) {
                        return new DailyTabController(scheduleService, taskService, projectService);
                    }
                    if (type == ScheduleTabController.class) {
                        return new ScheduleTabController(scheduleService, taskService);
                    }
                    if (type == ProjectsTabController.class) {
                        return new ProjectsTabController(scheduleService, taskService, projectService);
                    }
                    try {
                        return type.getDeclaredConstructor().newInstance();
                    } catch (Exception e) {
                        throw new IllegalStateException("Cannot create controller: " + type.getName(), e);
                    }
                });
        Scene scene = new Scene(loader.load(), 1200, 740);
        scene.getStylesheets()
                .add(Objects.requireNonNull(Main.class.getResource("/com/nexus/css/nexus.css"))
                        .toExternalForm());
        primaryStage.setTitle(AppInfo.title());
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

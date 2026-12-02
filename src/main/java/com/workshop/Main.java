package com.workshop;

import com.workshop.db.DatabaseManager;
import com.workshop.db.EventDAO;
import com.workshop.db.ProjectDAO;
import com.workshop.db.SlotDAO;
import com.workshop.db.TaskDAO;
import com.workshop.service.ProjectService;
import com.workshop.service.RecurrenceService;
import com.workshop.service.ScheduleService;
import com.workshop.service.SyncService;
import com.workshop.service.TaskService;
import com.workshop.ui.DailyTabController;
import com.workshop.ui.MainController;
import com.workshop.ui.ScheduleTabController;
import com.workshop.ui.ProjectsTabController;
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
        taskService.setProjectDeadlineResolver(projectService::effectiveDeadlineOf);
        ScheduleService scheduleService = new ScheduleService(slotDAO, eventDAO, taskDAO, taskService);
        SyncService syncService = new SyncService();

        FXMLLoader loader =
                new FXMLLoader(Objects.requireNonNull(Main.class.getResource("/com/workshop/fxml/main.fxml")));
        loader.setControllerFactory(
                type -> {
                    if (type == MainController.class) {
                        return new MainController(scheduleService, taskService, syncService);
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
                .add(Objects.requireNonNull(Main.class.getResource("/com/workshop/css/workshop.css"))
                        .toExternalForm());
        primaryStage.setTitle(AppInfo.title());
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

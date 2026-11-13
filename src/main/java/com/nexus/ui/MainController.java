package com.nexus.ui;

import com.nexus.service.ScheduleService;
import com.nexus.service.TaskService;

import javafx.fxml.FXML;
import javafx.scene.control.TabPane;

/** Shell controller: wires tab controllers and refreshes on tab selection. */
public final class MainController {

    @FXML private TabPane mainTabPane;

    @FXML private DailyTabController dailyController;
    @FXML private ScheduleTabController scheduleController;
    @FXML private ProjectsTabController projectsController;

    @SuppressWarnings("unused")
    public MainController(ScheduleService scheduleService, TaskService taskService) {}

    @FXML
    private void initialize() {
        scheduleController.setDailyRefresher(dailyController);
        projectsController.setDailyRefresher(dailyController);

        scheduleController.refresh();
        projectsController.refresh();

        mainTabPane
                .getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (o, a, b) -> {
                            if (b == null) {
                                return;
                            }
                            switch (b.getText()) {
                                case "Home" -> dailyController.refreshDailyView();
                                case "Schedule" -> scheduleController.refresh();
                                case "Projects" -> projectsController.refresh();
                                default -> {}
                            }
                        });
    }
}

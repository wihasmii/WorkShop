package com.workshop.ui;

import com.workshop.service.ScheduleService;
import com.workshop.service.SyncService;
import com.workshop.service.TaskService;
import com.workshop.ui.dialog.SyncSettingsDialog;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.StackPane;

import java.util.List;

/** Shell controller: wires tab controllers and refreshes on tab selection. */
public final class MainController {

    @FXML private TabPane mainTabPane;
    @FXML private Button syncButton;
    @FXML private StackPane appHeader;
    @FXML private Label appTitle;
    @FXML private ToggleButton homeNav;
    @FXML private ToggleButton scheduleNav;
    @FXML private ToggleButton projectsNav;

    @FXML private DailyTabController dailyController;
    @FXML private ScheduleTabController scheduleController;
    @FXML private ProjectsTabController projectsController;

    private final SyncService syncService;

    public MainController(
            ScheduleService scheduleService, TaskService taskService, SyncService syncService) {
        this.syncService = syncService;
    }

    @FXML
    private void initialize() {
        appTitle.prefWidthProperty().bind(appHeader.widthProperty().divide(3));
        appTitle.maxWidthProperty().bind(appTitle.prefWidthProperty());
        wireHeaderNav();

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

    private void wireHeaderNav() {
        List<ToggleButton> navs = List.of(homeNav, scheduleNav, projectsNav);
        ToggleGroup group = new ToggleGroup();
        for (int i = 0; i < navs.size(); i++) {
            ToggleButton nav = navs.get(i);
            nav.setToggleGroup(group);
            int index = i;
            nav.setOnAction(e -> mainTabPane.getSelectionModel().select(index));
        }
        group.selectedToggleProperty()
                .addListener(
                        (o, previous, selected) -> {
                            if (selected == null && previous != null) {
                                previous.setSelected(true);
                            }
                        });
        mainTabPane
                .getSelectionModel()
                .selectedIndexProperty()
                .addListener((o, a, b) -> selectNav(navs, b.intValue()));
        selectNav(navs, mainTabPane.getSelectionModel().getSelectedIndex());
    }

    private static void selectNav(List<ToggleButton> navs, int index) {
        if (index >= 0 && index < navs.size()) {
            navs.get(index).setSelected(true);
        }
    }

    @FXML
    private void onSync() {
        SyncSettingsDialog.show(
                syncButton.getScene().getWindow(),
                syncService,
                () -> {
                    scheduleController.refresh();
                    projectsController.refresh();
                    dailyController.refreshDailyView();
                });
    }
}

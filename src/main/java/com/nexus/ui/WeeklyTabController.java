package com.nexus.ui;

import com.nexus.model.RecurringSlot;
import com.nexus.service.ScheduleService;
import com.nexus.service.ServiceException;
import com.nexus.service.TaskService;
import com.nexus.ui.dialog.FormDialogSupport;
import com.nexus.ui.dialog.SlotFormDialog;
import com.nexus.ui.support.UiSupport;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class WeeklyTabController {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final int WEEK_GRID_START_HOUR = 6;
    private static final int WEEK_GRID_END_HOUR = 22;
    private static final double WEEK_PX_PER_MINUTE = 0.52;

    private final ScheduleService scheduleService;
    @SuppressWarnings("unused")
    private final TaskService taskService;

    private DailyViewRefresher dailyRefresher = () -> {};

    private RecurringSlot selectedWeeklySlot;

    @FXML private ScrollPane weeklyScroll;
    @FXML private Label weeklySelectionLabel;

    public WeeklyTabController(ScheduleService scheduleService, TaskService taskService) {
        this.scheduleService = scheduleService;
        this.taskService = taskService;
    }

    public void setDailyRefresher(DailyViewRefresher dailyRefresher) {
        this.dailyRefresher = dailyRefresher != null ? dailyRefresher : () -> {};
    }

    public void refresh() {
        refreshWeeklyGrid();
    }

    @FXML
    private void onSlotAdd() {
        SlotFormDialog.show(stage(), null)
                .ifPresent(
                        slot -> {
                            try {
                                scheduleService.createSlot(
                                        slot.getTitle(),
                                        DayOfWeek.of(slot.getDayOfWeek()),
                                        slot.getStartTime(),
                                        slot.getEndTime(),
                                        slot.isWorkBlock());
                                refreshWeeklyGrid();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not create slot", ex);
                            }
                        });
    }

    @FXML
    private void onSlotEdit() {
        RecurringSlot sel = selectedWeeklySlot;
        if (sel == null) {
            return;
        }
        SlotFormDialog.show(stage(), sel)
                .ifPresent(
                        slot -> {
                            try {
                                scheduleService.updateSlot(slot);
                                refreshWeeklyGrid();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not update slot", ex);
                            }
                        });
    }

    @FXML
    private void onSlotDelete() {
        RecurringSlot sel = selectedWeeklySlot;
        if (sel == null) {
            return;
        }
        if (!FormDialogSupport.confirmDelete(
                stage(),
                "Delete weekly slot \"" + sel.getTitle() + "\"?",
                "This removes the slot from the weekly template.")) {
            return;
        }
        try {
            scheduleService.deleteSlot(sel.getId());
            selectedWeeklySlot = null;
            updateWeeklySelectionLabel();
            refreshWeeklyGrid();
            dailyRefresher.refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete slot", ex);
        }
    }

    @FXML
    private void onSlotRefresh() {
        refreshWeeklyGrid();
    }

    private void refreshWeeklyGrid() {
        List<RecurringSlot> slots = scheduleService.listAllSlots();
        if (slots.isEmpty()) {
            selectedWeeklySlot = null;
            if (weeklySelectionLabel != null) {
                weeklySelectionLabel.setText("No weekly slots — click Add slot.");
            }
            Label empty = UiSupport.emptyStateLabel("No weekly slots yet. Click Add slot.");
            VBox box = new VBox(empty);
            box.setAlignment(Pos.CENTER);
            box.setMinHeight(200);
            weeklyScroll.setContent(box);
            return;
        }
        if (selectedWeeklySlot != null) {
            selectedWeeklySlot =
                    slots.stream()
                            .filter(s -> s.getId().equals(selectedWeeklySlot.getId()))
                            .findFirst()
                            .orElse(null);
        }
        weeklyScroll.setContent(buildWeeklyGrid(slots));
        updateWeeklySelectionLabel();
    }

    private void updateWeeklySelectionLabel() {
        if (weeklySelectionLabel == null) {
            return;
        }
        if (selectedWeeklySlot == null) {
            weeklySelectionLabel.setText("Click a block to select.");
        } else {
            weeklySelectionLabel.setText(
                    "Selected: "
                            + selectedWeeklySlot.getTitle()
                            + " ("
                            + DayOfWeek.of(selectedWeeklySlot.getDayOfWeek())
                                    .getDisplayName(TextStyle.SHORT, Locale.getDefault())
                            + " "
                            + TIME.format(selectedWeeklySlot.getStartTime())
                            + "–"
                            + TIME.format(selectedWeeklySlot.getEndTime())
                            + ")");
        }
    }

    private void selectWeeklySlot(RecurringSlot slot) {
        selectedWeeklySlot = slot;
        updateWeeklySelectionLabel();
        if (weeklyScroll.getContent() instanceof Pane p) {
            p.lookupAll(".week-slot-block")
                    .forEach(
                            n -> {
                                if (n instanceof Region r) {
                                    r.getStyleClass().remove("work-slot-selected");
                                }
                            });
            String sid = slot.getId();
            p.lookupAll(".week-slot-block")
                    .forEach(
                            n -> {
                                if (n instanceof Region r && sid.equals(r.getUserData())) {
                                    r.getStyleClass().add("work-slot-selected");
                                }
                            });
        }
    }

    private Pane buildWeeklyGrid(List<RecurringSlot> slots) {
        Map<Integer, List<RecurringSlot>> byDay = new HashMap<>();
        for (int d = 1; d <= 7; d++) {
            byDay.put(d, new java.util.ArrayList<>());
        }
        for (RecurringSlot s : slots) {
            byDay.get(s.getDayOfWeek()).add(s);
        }
        for (List<RecurringSlot> list : byDay.values()) {
            list.sort((a, b) -> a.getStartTime().compareTo(b.getStartTime()));
        }

        int startMin = WEEK_GRID_START_HOUR * 60;
        int endMin = WEEK_GRID_END_HOUR * 60;
        double columnHeight = (endMin - startMin) * WEEK_PX_PER_MINUTE;

        HBox root = new HBox(4);
        VBox ruler = new VBox();
        ruler.setPrefWidth(52);
        Region spacer = new Region();
        spacer.setPrefHeight(18);
        ruler.getChildren().add(spacer);
        for (int h = WEEK_GRID_START_HOUR; h < WEEK_GRID_END_HOUR; h++) {
            Label lab = new Label(String.format("%02d:00", h));
            lab.setPrefHeight(60 * WEEK_PX_PER_MINUTE);
            ruler.getChildren().add(lab);
        }
        root.getChildren().add(ruler);

        for (DayOfWeek dow : DayOfWeek.values()) {
            int dayVal = dow.getValue();
            StackPane column = new StackPane();
            column.setPrefWidth(108);
            column.setMinHeight(columnHeight);

            Region bg = new Region();
            bg.setPrefSize(108, columnHeight);
            bg.setStyle("-fx-background-color: rgba(0,0,0,0.04);");
            column.getChildren().add(bg);

            Pane overlay = new Pane();
            overlay.setPrefSize(108, columnHeight);
            overlay.setMinHeight(columnHeight);
            for (RecurringSlot s : byDay.get(dayVal)) {
                int sm = s.getStartTime().getHour() * 60 + s.getStartTime().getMinute();
                int em = s.getEndTime().getHour() * 60 + s.getEndTime().getMinute();
                sm = Math.max(sm, startMin);
                em = Math.min(em, endMin);
                if (em <= sm) {
                    continue;
                }
                double y = (sm - startMin) * WEEK_PX_PER_MINUTE;
                double h = Math.max(6, (em - sm) * WEEK_PX_PER_MINUTE);
                Label block = new Label(s.getTitle() + "\n" + TIME.format(s.getStartTime()));
                block.setUserData(s.getId());
                block.getStyleClass().add("week-slot-block");
                if (s.isWorkBlock()) {
                    block.getStyleClass().add("week-slot-work");
                }
                block.setLayoutX(2);
                block.setLayoutY(y);
                block.setPrefSize(104, h);
                block.setMaxSize(104, h);
                block.setWrapText(true);
                block.setOnMouseClicked(ev -> selectWeeklySlot(s));
                overlay.getChildren().add(block);
            }
            column.getChildren().add(overlay);

            VBox header = new VBox();
            Label hlab = new Label(dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()));
            hlab.setStyle("-fx-font-weight: bold;");
            header.getChildren().add(hlab);
            VBox colBox = new VBox(4, header, column);
            HBox.setHgrow(column, Priority.SOMETIMES);
            root.getChildren().add(colBox);
        }

        if (selectedWeeklySlot != null) {
            javafx.application.Platform.runLater(() -> selectWeeklySlot(selectedWeeklySlot));
        }
        return root;
    }

    private Stage stage() {
        return UiSupport.stage(weeklyScroll);
    }
}

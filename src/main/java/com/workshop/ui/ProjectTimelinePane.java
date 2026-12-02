package com.workshop.ui;

import com.workshop.service.ProjectTimeline;
import com.workshop.service.TimelineMarker;

import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Draws one project timeline. Dragging a marker reports a new date; clicking a child project opens it. */
public final class ProjectTimelinePane extends Pane {

    private static final double LEFT = 16;
    private static final double TRACK_Y = 86;
    private static final double DRAG_THRESHOLD = 4;

    private ProjectTimeline timeline;
    private LocalDate zoomEnd;
    private BiConsumer<TimelineMarker, LocalDate> onMove = (marker, date) -> {};
    private Consumer<String> onOpenChild = id -> {};
    private Consumer<LocalDate> onZoom = date -> {};
    private final List<MarkerView> markers = new ArrayList<>();
    private Line axis;

    public ProjectTimelinePane() {
        setPrefHeight(148);
        setMinHeight(148);
        setMaxHeight(148);
        setMaxWidth(Double.MAX_VALUE);
        getStyleClass().add("project-timeline");
        widthProperty().addListener((o, a, b) -> layoutMarkers());
    }

    public void setOnMove(BiConsumer<TimelineMarker, LocalDate> onMove) {
        this.onMove = onMove != null ? onMove : (marker, date) -> {};
    }

    public void setOnOpenChild(Consumer<String> onOpenChild) {
        this.onOpenChild = onOpenChild != null ? onOpenChild : id -> {};
    }

    public void setOnDeadlineZoom(Consumer<LocalDate> onZoom) {
        this.onZoom = onZoom != null ? onZoom : date -> {};
    }

    public void setZoomEnd(LocalDate zoomEnd) {
        this.zoomEnd = zoomEnd;
        layoutMarkers();
    }

    public void clearZoom() {
        setZoomEnd(null);
    }

    public boolean isZoomed() {
        return zoomEnd != null;
    }

    public void setTimeline(ProjectTimeline timeline) {
        this.timeline = timeline;
        getChildren().clear();
        markers.clear();
        axis = null;
        if (timeline == null) {
            return;
        }
        axis = new Line();
        axis.getStyleClass().add("timeline-axis");
        axis.setStartY(TRACK_Y);
        axis.setEndY(TRACK_Y);
        getChildren().add(axis);

        Label startLabel = axisLabel(timeline.rangeStart().toString());
        startLabel.setUserData("range-start");
        Label endLabel = axisLabel(visualEnd().toString());
        endLabel.setUserData("range-end");
        endLabel.translateXProperty().bind(endLabel.widthProperty().multiply(-1));
        getChildren().addAll(startLabel, endLabel);
        startLabel.setLayoutY(TRACK_Y + 10);
        endLabel.setLayoutY(TRACK_Y + 10);

        addMarker(timeline.finalDeadline(), 0);
        int index = 0;
        for (TimelineMarker marker : timeline.markers()) {
            addMarker(marker, index++);
        }
        layoutMarkers();
    }

    private void addMarker(TimelineMarker marker, int laneIndex) {
        Group group = new Group();
        boolean child = marker.kind() == TimelineMarker.Kind.CHILD_PROJECT;
        if (marker.kind() == TimelineMarker.Kind.FINAL) {
            Line stem = new Line(0, -34, 0, 16);
            stem.getStyleClass().add("timeline-final-line");
            Label label = markerLabel(marker.title() + "  " + marker.date());
            label.translateXProperty().bind(label.widthProperty().multiply(-0.5));
            label.setTranslateY(18);
            group.getChildren().addAll(stem, label);
        } else if (child) {
            Rectangle box = new Rectangle(-5, -5, 10, 10);
            box.getStyleClass().add("timeline-child");
            Label label = markerLabel(marker.title());
            label.translateXProperty().bind(label.widthProperty().multiply(-0.5));
            label.setTranslateY(laneIndex % 2 == 0 ? -36 : -18);
            group.getChildren().addAll(box, label);
        } else {
            Circle dot = new Circle(0, 0, 5);
            dot.getStyleClass().add("timeline-task");
            Label label = markerLabel(marker.title());
            label.translateXProperty().bind(label.widthProperty().multiply(-0.5));
            label.setTranslateY(laneIndex % 2 == 0 ? -36 : -18);
            group.getChildren().addAll(dot, label);
        }
        if (marker.done()) {
            group.getStyleClass().add("timeline-done");
        }
        group.setCursor(child ? Cursor.HAND : Cursor.H_RESIZE);
        wireDrag(group, marker);
        markers.add(new MarkerView(marker, group));
        getChildren().add(group);
    }

    private void wireDrag(Group group, TimelineMarker marker) {
        double[] origin = new double[1];
        boolean[] dragged = new boolean[1];
        group.addEventHandler(
                MouseEvent.MOUSE_PRESSED,
                event -> {
                    origin[0] = event.getScreenX();
                    dragged[0] = false;
                    event.consume();
                });
        group.addEventHandler(
                MouseEvent.MOUSE_DRAGGED,
                event -> {
                    if (Math.abs(event.getScreenX() - origin[0]) > DRAG_THRESHOLD) {
                        dragged[0] = true;
                    }
                    double x = clampX(sceneToLocal(event.getScreenX(), event.getScreenY()).getX());
                    group.setLayoutX(x);
                    event.consume();
                });
        group.addEventHandler(
                MouseEvent.MOUSE_RELEASED,
                event -> {
                    event.consume();
                    if (timeline == null) {
                        return;
                    }
                    if (dragged[0]) {
                        onMove.accept(marker, dateAtVisual(fractionAt(group.getLayoutX())));
                    } else if (marker.kind() == TimelineMarker.Kind.CHILD_PROJECT) {
                        onOpenChild.accept(marker.id());
                    } else {
                        onZoom.accept(marker.date());
                    }
                });
    }

    private void layoutMarkers() {
        if (timeline == null || axis == null || getWidth() <= LEFT * 2) {
            return;
        }
        double right = getWidth() - LEFT;
        axis.setStartX(LEFT);
        axis.setEndX(right);
        LocalDate end = visualEnd();
        for (MarkerView view : markers) {
            if (view.marker().date().isAfter(end)) {
                view.node().setVisible(false);
                continue;
            }
            view.node().setVisible(true);
            double x = LEFT + visualFraction(view.marker().date()) * (right - LEFT);
            view.node().setLayoutX(x);
            view.node().setLayoutY(TRACK_Y);
        }
        if (!getChildren().isEmpty()) {
            for (var node : getChildren()) {
                if (node instanceof Label label && "range-start".equals(label.getUserData())) {
                    label.setLayoutX(LEFT);
                    label.setText(timeline.rangeStart().toString());
                } else if (node instanceof Label label && "range-end".equals(label.getUserData())) {
                    label.setLayoutX(right);
                    label.setText(end.toString());
                }
            }
        }
    }

    private LocalDate visualEnd() {
        if (timeline == null) {
            return LocalDate.now();
        }
        if (zoomEnd == null) {
            return timeline.rangeEnd();
        }
        if (zoomEnd.isBefore(timeline.rangeStart())) {
            return timeline.rangeStart();
        }
        return zoomEnd.isAfter(timeline.rangeEnd()) ? timeline.rangeEnd() : zoomEnd;
    }

    private double visualFraction(LocalDate date) {
        LocalDate start = timeline.rangeStart();
        LocalDate end = visualEnd();
        long span = java.time.temporal.ChronoUnit.DAYS.between(start, end);
        if (span <= 0) {
            return 1.0;
        }
        long days = java.time.temporal.ChronoUnit.DAYS.between(start, date);
        if (days <= 0) {
            return 0.0;
        }
        if (days >= span) {
            return 1.0;
        }
        return days / (double) span;
    }

    private LocalDate dateAtVisual(double fraction) {
        LocalDate start = timeline.rangeStart();
        LocalDate end = visualEnd();
        long span = java.time.temporal.ChronoUnit.DAYS.between(start, end);
        if (span <= 0) {
            return end;
        }
        double clamped = Math.max(0.0, Math.min(1.0, fraction));
        return start.plusDays(Math.round(clamped * span));
    }

    private double clampX(double x) {
        double right = Math.max(LEFT + 1, getWidth() - LEFT);
        return Math.max(LEFT, Math.min(right, x));
    }

    private double fractionAt(double x) {
        double right = Math.max(LEFT + 1, getWidth() - LEFT);
        return (clampX(x) - LEFT) / (right - LEFT);
    }

    private static Label axisLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("timeline-label");
        return label;
    }

    private static Label markerLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("timeline-label");
        return label;
    }

    private record MarkerView(TimelineMarker marker, Group node) {}
}

package com.workshop.model;

import com.workshop.model.enums.ProjectColor;

import java.util.Objects;
import java.util.Optional;

/** Named color group for weekly slots (e.g. School, Fitness). */
public final class SlotGroup {

    private final String id;
    private String name;
    private ProjectColor color;

    public SlotGroup(String id, String name, ProjectColor color) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Objects.requireNonNull(name, "name");
        this.color = Objects.requireNonNull(color, "color");
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    public ProjectColor getColor() {
        return color;
    }

    public void setColor(ProjectColor color) {
        this.color = Objects.requireNonNull(color, "color");
    }

    public Optional<ProjectColor> colorOptional() {
        return Optional.ofNullable(color);
    }
}

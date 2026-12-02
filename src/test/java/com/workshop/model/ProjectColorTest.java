package com.workshop.model;

import com.workshop.model.enums.ProjectColor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectColorTest {

    @Test
    void retiredGreensReadAsEmerald() {
        assertEquals(ProjectColor.EMERALD, ProjectColor.fromDb("FOREST").orElseThrow());
        assertEquals(ProjectColor.EMERALD, ProjectColor.fromDb("GREEN").orElseThrow());
        assertEquals(ProjectColor.TEAL, ProjectColor.fromDb("TEAL").orElseThrow());
    }
}

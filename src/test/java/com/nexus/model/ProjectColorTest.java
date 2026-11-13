package com.nexus.model;

import com.nexus.model.enums.ProjectColor;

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

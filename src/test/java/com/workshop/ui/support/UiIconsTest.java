package com.workshop.ui.support;

import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiIconsTest {

    @Test
    void horizonGlyphsMatchVocabulary() {
        assertEquals(UiIcons.GLYPH_BACKLOG, UiIcons.horizonGlyph(Horizon.BACKLOG));
        assertEquals(UiIcons.GLYPH_RECURRING, UiIcons.horizonGlyph(Horizon.DAILY));
        assertEquals(UiIcons.GLYPH_RECURRING, UiIcons.horizonGlyph(Horizon.WEEKLY_BACKLOG));
        assertEquals(UiIcons.GLYPH_RECURRING, UiIcons.horizonGlyph(Horizon.WEEKLY_SCHEDULE));
        assertEquals(UiIcons.GLYPH_DEADLINE, UiIcons.horizonGlyph(Horizon.EVENT_ANCHORED));
    }

    @Test
    void horizonLabelsAreReadable() {
        assertEquals("Backlog", UiIcons.horizonLabel(Horizon.BACKLOG));
        assertEquals("Daily", UiIcons.horizonLabel(Horizon.DAILY));
        assertEquals("Weekly", UiIcons.horizonLabel(Horizon.WEEKLY_BACKLOG));
        assertEquals("Weekly schedule", UiIcons.horizonLabel(Horizon.WEEKLY_SCHEDULE));
        assertEquals("Deadline", UiIcons.horizonLabel(Horizon.EVENT_ANCHORED));
    }

    @Test
    void priorityGlyphsHighAndMediumOnly() {
        assertEquals(Optional.of(UiIcons.GLYPH_PRIORITY), UiIcons.priorityGlyph(Priority.HIGH));
        assertEquals(Optional.of(UiIcons.GLYPH_PRIORITY), UiIcons.priorityGlyph(Priority.MEDIUM));
        assertTrue(UiIcons.priorityGlyph(Priority.LOW).isEmpty());
    }
}

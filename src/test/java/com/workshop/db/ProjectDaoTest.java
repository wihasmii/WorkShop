package com.workshop.db;

import com.workshop.MemoryDbExtension;
import com.workshop.model.CalendarEvent;
import com.workshop.model.Project;
import com.workshop.model.enums.ProjectStatus;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class ProjectDaoTest {

    @Test
    void insertUpdateAndListChildrenOpenBeforeDone() throws SQLException {
        ProjectDAO dao = new ProjectDAO();
        LocalDateTime created = LocalDateTime.of(2026, 10, 7, 12, 0);
        dao.insert(project("root", "Root", null, null, null, ProjectStatus.OPEN, 0, created));
        dao.insert(project("done-child", "Zed", "root", null, null, ProjectStatus.DONE, 1, created));
        dao.insert(project("open-child", "Alpha", "root", null, null, ProjectStatus.OPEN, 2, created));

        var children = dao.findChildren("root");
        assertEquals(2, children.size());
        assertEquals("open-child", children.get(0).getId());
        assertEquals("done-child", children.get(1).getId());
        assertEquals(1, dao.findChildren(null).size());

        Project open = dao.findById("open-child").orElseThrow();
        open.setTitle("Beta");
        open.setNotes("notes");
        dao.update(open);
        assertEquals("Beta", dao.findById("open-child").orElseThrow().getTitle());
        assertEquals("notes", dao.findById("open-child").orElseThrow().getNotes().orElseThrow());
    }

    @Test
    void deleteParentWithChildIsRejected() throws SQLException {
        ProjectDAO dao = new ProjectDAO();
        LocalDateTime created = LocalDateTime.of(2026, 10, 7, 12, 0);
        dao.insert(project("parent", "Parent", null, null, null, ProjectStatus.OPEN, null, created));
        dao.insert(project("child", "Child", "parent", null, null, ProjectStatus.OPEN, null, created));
        assertThrows(SQLException.class, () -> dao.delete("parent"));
        assertTrue(dao.findById("parent").isPresent());
    }

    @Test
    void effectiveDeadlineFollowsAnchorEvent() throws SQLException {
        EventDAO events = new EventDAO();
        events.insert(
                new CalendarEvent(
                        "evt",
                        "Launch",
                        LocalDate.of(2026, 11, 1),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        null));
        ProjectDAO dao = new ProjectDAO();
        dao.insert(
                project(
                        "anchored",
                        "Prep",
                        null,
                        "evt",
                        -3,
                        ProjectStatus.OPEN,
                        null,
                        LocalDateTime.of(2026, 10, 1, 8, 0)));
        Project loaded = dao.findById("anchored").orElseThrow();
        assertEquals(
                LocalDate.of(2026, 10, 29),
                loaded.effectiveDeadline(events.findAllAsMap()).orElseThrow());
        assertTrue(loaded.effectiveDeadline(Map.of()).isEmpty());
    }

    private static Project project(
            String id,
            String title,
            String parentId,
            String anchorId,
            Integer offset,
            ProjectStatus status,
            Integer sortOrder,
            LocalDateTime created) {
        return new Project(id, title, null, parentId, anchorId, offset, status, sortOrder, created);
    }
}

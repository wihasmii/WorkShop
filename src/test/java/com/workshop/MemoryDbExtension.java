package com.workshop;

import com.workshop.db.DatabaseManager;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Resets SQLite to an in-memory database and applies schema before each test.
 */
public final class MemoryDbExtension implements BeforeEachCallback, AfterEachCallback {

    @Override
    public void beforeEach(ExtensionContext context) throws Exception {
        System.setProperty(DatabaseManager.DB_URL_PROPERTY, "jdbc:sqlite::memory:");
        DatabaseManager.resetConnectionForTests();
        DatabaseManager.initializeSchema();
    }

    @Override
    public void afterEach(ExtensionContext context) throws Exception {
        DatabaseManager.resetConnectionForTests();
        System.clearProperty(DatabaseManager.DB_URL_PROPERTY);
    }
}

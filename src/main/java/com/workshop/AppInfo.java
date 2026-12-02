package com.workshop;

import java.nio.file.Path;

/** Application metadata (version from JAR manifest, default data paths). */
public final class AppInfo {

    private AppInfo() {}

    public static String version() {
        String v = AppInfo.class.getPackage().getImplementationVersion();
        return v != null && !v.isBlank() ? v : "dev";
    }

    public static String title() {
        return "WorkShop " + version();
    }

    /** Default SQLite file: {@code ~/.workshop/workshop.db} (see {@link com.workshop.db.DatabaseManager}). */
    public static Path defaultDatabaseFile() {
        return Path.of(System.getProperty("user.home"), ".workshop", "workshop.db");
    }
}

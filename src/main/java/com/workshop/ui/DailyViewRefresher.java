package com.workshop.ui;

/** Callback from other tabs when schedule/tasks change the daily view. */
@FunctionalInterface
public interface DailyViewRefresher {
    void refreshDailyView();
}

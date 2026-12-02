package com.workshop.service;

/** Completed vs total direct children (child projects and tasks assigned to this project). */
public record ProjectProgress(int completed, int total) {}

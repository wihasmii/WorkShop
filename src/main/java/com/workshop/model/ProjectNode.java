package com.workshop.model;

import java.util.List;

/** One project and its direct descendants, for the Projects tree. */
public record ProjectNode(Project project, List<ProjectNode> children) {}

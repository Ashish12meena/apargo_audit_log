package com.apargo.services.audit.application.query;

import java.time.Instant;
import java.util.List;

/**
 * One activity-feed read: the newest allow-listed, successful events of one project in {@code [from, to)}.
 * Served by the {@code org_project_type_time} index.
 */
public record ActivityQuery(long orgId, long projectId, List<String> eventTypes, Instant from, Instant to) {

    public ActivityQuery {
        eventTypes = List.copyOf(eventTypes);
    }
}

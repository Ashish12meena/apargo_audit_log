package com.apargo.services.audit.application.query;

import java.time.Instant;

/**
 * Filters of an audit log search. A {@code scope} without organizations is allowed only for internal trace
 * lookups.
 */
public record AuditLogFilter(
        OrgScope scope,
        Long projectId,
        String module,
        String eventType,
        String status,
        String actorType,
        String actorId,
        String entityType,
        String entityId,
        String sourceService,
        String channel,
        String errorCode,
        String traceId,
        Instant from,
        Instant to) {

    public AuditLogFilter withRange(TimeRange range) {
        return new AuditLogFilter(scope, projectId, module, eventType, status, actorType, actorId, entityType,
                entityId, sourceService, channel, errorCode, traceId, range.from(), range.to());
    }
}

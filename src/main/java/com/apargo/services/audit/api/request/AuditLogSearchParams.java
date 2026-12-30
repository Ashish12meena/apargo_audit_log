package com.apargo.services.audit.api.request;

import java.time.Instant;

import com.apargo.services.audit.api.context.RequestContext;
import com.apargo.services.audit.application.query.AuditLogFilter;
import com.apargo.services.audit.application.query.OrgScope;

/**
 * Query parameters of the audit log list. Tenant scope is never one of them: it comes from
 * {@code X-Org-Id} / {@code X-Project-Id}, or from the {@link OrgScope} of the organization and system routes. Validation happens in the query service so every
 * route applies the same rules.
 */
public record AuditLogSearchParams(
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
        Instant to,
        String cursor,
        Integer size) {

    public AuditLogFilter toFilter(RequestContext context) {
        return toFilter(context, traceId);
    }

    public AuditLogFilter toFilter(RequestContext context, String traceIdOverride) {
        return toFilter(OrgScope.of(context.orgId()), context.projectId(), traceIdOverride);
    }

    public AuditLogFilter toFilter(OrgScope scope, Long projectId) {
        return toFilter(scope, projectId, traceId);
    }

    private AuditLogFilter toFilter(OrgScope scope, Long projectId, String traceIdFilter) {
        return new AuditLogFilter(scope, projectId, blankToNull(module), blankToNull(eventType),
                blankToNull(status), blankToNull(actorType), blankToNull(actorId), blankToNull(entityType),
                blankToNull(entityId), blankToNull(sourceService), blankToNull(channel), blankToNull(errorCode),
                blankToNull(traceIdFilter), from, to);
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

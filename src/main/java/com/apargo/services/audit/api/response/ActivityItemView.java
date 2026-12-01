package com.apargo.services.audit.api.response;

import java.time.Instant;

import com.apargo.platform.contract.audit.AuditActorDto;
import com.apargo.platform.contract.audit.AuditEntityDto;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * One item of the Recent Activity feed. Slim on purpose: no {@code ip}, {@code userAgent},
 * {@code changes} or {@code metadata}, because every user of the project sees the feed.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ActivityItemView(
        String eventId,
        String eventType,
        String module,
        String title,
        AuditEntityDto entity,
        AuditActorDto actor,
        Instant occurredAt) {
}

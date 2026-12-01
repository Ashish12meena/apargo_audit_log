package com.apargo.services.audit.application.query;

import java.time.Instant;

import com.apargo.platform.contract.audit.AuditActorDto;
import com.apargo.platform.contract.audit.AuditEntityDto;

/**
 * One activity-feed item: a slim view of an audit log. It never carries {@code ip}, {@code userAgent},
 * {@code changes} or {@code metadata}, because every user of the project can read the feed.
 *
 * @param title display text built on the server, e.g. {@code Campaign "Diwali Sale" completed}
 */
public record ActivityEntry(
        String eventId,
        String eventType,
        String module,
        String title,
        AuditEntityDto entity,
        AuditActorDto actor,
        Instant occurredAt) {
}

package com.apargo.services.audit.application.query;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.apargo.platform.contract.audit.AuditActorDto;
import com.apargo.services.audit.application.port.out.AuditLogReader;
import com.apargo.services.audit.common.error.ApiException;
import com.apargo.services.audit.common.error.ErrorCode;
import com.apargo.services.audit.domain.model.AuditLog;

/**
 * The dashboard Recent Activity feed: the newest allow-listed, successful audit events of one project,
 * as slim items with a display title. Looks back {@link QuerySettings#maxRange()}; older data is archived.
 */
public final class ActivityFeedService {

    private final AuditLogReader reader;
    private final QuerySettings settings;
    private final Clock clock;
    private final List<String> eventTypes;

    public ActivityFeedService(AuditLogReader reader, QuerySettings settings, Clock clock, List<String> eventTypes) {
        this.reader = Objects.requireNonNull(reader);
        this.settings = Objects.requireNonNull(settings);
        this.clock = Objects.requireNonNull(clock);
        if (eventTypes == null || eventTypes.isEmpty()) {
            throw new IllegalArgumentException("eventTypes must not be empty");
        }
        this.eventTypes = List.copyOf(eventTypes);
    }

    /**
     * @param orgId     tenant scope from {@code X-Org-Id}
     * @param projectId project scope from {@code X-Project-Id}; required, the feed is per project
     */
    public CursorResult<ActivityEntry> recent(Long orgId, Long projectId, String cursor, Integer size) {
        if (orgId == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "X-Org-Id is required");
        }
        if (projectId == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "X-Project-Id is required for the activity feed");
        }
        int limit = settings.resolvePageSize(size);
        PageCursor after = CursorCodec.decode(cursor);
        Instant now = clock.instant();
        ActivityQuery query = new ActivityQuery(orgId, projectId, eventTypes, now.minus(settings.maxRange()), now);

        Slice<AuditLog> slice = reader.recentActivity(query, after, limit);
        List<ActivityEntry> items = slice.items().stream().map(ActivityFeedService::toEntry).toList();
        return new CursorResult<>(items, limit, nextCursor(slice));
    }

    /** Drops everything the feed must not show; {@code actor.impersonatorId} is dropped too. */
    static ActivityEntry toEntry(AuditLog log) {
        AuditActorDto actor = log.actor() == null ? null
                : new AuditActorDto(log.actor().type(), log.actor().id(), log.actor().name(), null);
        return new ActivityEntry(log.eventId(), log.eventType(), log.module(),
                ActivityTitles.of(log.eventType(), log.entity()), log.entity(), actor, log.occurredAt());
    }

    private static String nextCursor(Slice<AuditLog> slice) {
        if (!slice.hasMore() || slice.items().isEmpty()) {
            return null;
        }
        AuditLog last = slice.items().get(slice.items().size() - 1);
        return CursorCodec.encode(new PageCursor(last.occurredAt(), last.eventId()));
    }
}

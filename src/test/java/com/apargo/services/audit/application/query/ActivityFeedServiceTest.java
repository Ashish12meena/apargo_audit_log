package com.apargo.services.audit.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.apargo.platform.contract.audit.AuditActorDto;
import com.apargo.platform.contract.audit.AuditChangeDto;
import com.apargo.platform.contract.audit.AuditEntityDto;
import com.apargo.platform.contract.audit.AuditEventStatus;
import com.apargo.platform.contract.identity.ActorType;
import com.apargo.services.audit.application.port.out.AuditLogReader;
import com.apargo.services.audit.common.error.ApiException;
import com.apargo.services.audit.common.error.ErrorCode;
import com.apargo.services.audit.domain.model.AuditLog;

class ActivityFeedServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final String E1 = "01a1b3da-e2ef-7a35-9165-c3402855b1e1";
    private static final String E2 = "01a1b3da-e2ef-7a35-9165-c3402855b1e2";
    private static final List<String> TYPES = List.of("CAMPAIGN_COMPLETED", "TEMPLATE_APPROVED");
    private static final QuerySettings SETTINGS =
            new QuerySettings(Duration.ofDays(7), Duration.ofDays(31), 20, 100, 1000);

    private final FakeReader reader = new FakeReader();
    private final ActivityFeedService service =
            new ActivityFeedService(reader, SETTINGS, Clock.fixed(NOW, ZoneOffset.UTC), TYPES);

    @Test
    void queriesOneProjectWithTheAllowListOverTheMaxRange() {
        service.recent(5L, 788L, null, 5);

        ActivityQuery query = reader.lastQuery;
        assertThat(query.orgId()).isEqualTo(5L);
        assertThat(query.projectId()).isEqualTo(788L);
        assertThat(query.eventTypes()).containsExactlyElementsOf(TYPES);
        assertThat(query.to()).isEqualTo(NOW);
        assertThat(query.from()).isEqualTo(NOW.minus(Duration.ofDays(31)));
        assertThat(reader.lastLimit).isEqualTo(5);
        assertThat(reader.lastAfter).isNull();
    }

    @Test
    void mapsToSlimItemsWithTitleAndNoPrivateFields() {
        reader.next = new Slice<>(List.of(log(E2, "CAMPAIGN_COMPLETED", "Diwali Sale")), false);

        CursorResult<ActivityEntry> result = service.recent(5L, 788L, null, 5);

        assertThat(result.items()).hasSize(1);
        ActivityEntry entry = result.items().get(0);
        assertThat(entry.title()).isEqualTo("Campaign \"Diwali Sale\" completed");
        assertThat(entry.actor().impersonatorId()).isNull();
        assertThat(entry.actor().id()).isEqualTo("529");
        assertThat(ActivityEntry.class.getRecordComponents())
                .extracting(c -> c.getName())
                .doesNotContain("ip", "userAgent", "changes", "metadata");
        assertThat(result.nextCursor()).isNull();
    }

    @Test
    void returnsACursorThatContinuesAfterTheLastItem() {
        reader.next = new Slice<>(List.of(log(E2, "TEMPLATE_APPROVED", "promo"),
                log(E1, "CAMPAIGN_COMPLETED", "Sale")), true);

        CursorResult<ActivityEntry> first = service.recent(5L, 788L, null, 2);
        assertThat(first.nextCursor()).isNotNull();

        service.recent(5L, 788L, first.nextCursor(), 2);
        assertThat(reader.lastAfter.eventId()).isEqualTo(E1);
    }

    @Test
    void requiresTheProjectHeader() {
        assertThatThrownBy(() -> service.recent(5L, null, null, 5))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.BAD_REQUEST));
        assertThat(reader.lastQuery).isNull();
    }

    @Test
    void rejectsAnOutOfRangeSize() {
        assertThatThrownBy(() -> service.recent(5L, 788L, null, 101))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    private static AuditLog log(String id, String type, String name) {
        Instant at = NOW.minusSeconds(60);
        return new AuditLog(id, 1, "messaging-service", type.substring(0, type.indexOf('_')), type,
                AuditEventStatus.SUCCESS, 5L, 788L, new AuditActorDto(ActorType.USER, "529", null, "999"),
                new AuditEntityDto("CAMPAIGN", "c-1", name),
                List.of(new AuditChangeDto("status", "RUNNING", "COMPLETED")), Map.of("secret", "x"), null, null,
                "req", "trace", "10.0.0.1", "Mozilla", at, at, at.plus(Duration.ofDays(30)));
    }

    private static final class FakeReader implements AuditLogReader {

        Slice<AuditLog> next = new Slice<>(List.of(), false);
        ActivityQuery lastQuery;
        PageCursor lastAfter;
        int lastLimit;

        @Override
        public Slice<AuditLog> recentActivity(ActivityQuery query, PageCursor after, int limit) {
            lastQuery = query;
            lastAfter = after;
            lastLimit = limit;
            return next;
        }

        @Override
        public Slice<AuditLog> search(AuditLogFilter filter, PageCursor after, int limit) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<AuditLog> findById(String eventId, OrgScope scope) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<StatsRow> stats(StatsQuery query, int maxRows) {
            return new ArrayList<>();
        }
    }
}

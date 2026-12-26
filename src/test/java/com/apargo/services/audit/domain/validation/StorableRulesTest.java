package com.apargo.services.audit.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.apargo.platform.contract.audit.AuditChangeDto;
import com.apargo.platform.contract.audit.AuditErrorCategory;
import com.apargo.platform.contract.audit.AuditErrorDto;
import com.apargo.platform.contract.audit.AuditEventDto;
import com.apargo.platform.contract.audit.AuditEventStatus;
import com.apargo.services.audit.TestEvents;
import com.apargo.services.audit.common.enums.DeadLetterReason;
import com.apargo.services.audit.domain.event.AccessEventMessage;

/** Content MongoDB cannot store must be rejected up front, or it blocks the whole batch. */
class StorableRulesTest {

    private static final Map<String, Object> NULL_CHARACTER_KEY = Map.of("a", List.of(Map.of("b\0c", 1)));

    private final AuditEventRules auditRules = new AuditEventRules(TestEvents.POLICY);

    @Test
    void rejectsANullCharacterInAnyFreeFormKey() {
        assertRejected(TestEvents.auditBuilder().metadata(NULL_CHARACTER_KEY).build(),
                "metadata has a key with a null character");
        assertRejected(TestEvents.auditBuilder().change("x", NULL_CHARACTER_KEY, null).build(),
                "changes[1].oldValue has a key with a null character");
        assertRejected(TestEvents.auditBuilder().change("x", null, NULL_CHARACTER_KEY).build(),
                "changes[1].newValue has a key with a null character");
        assertRejected(TestEvents.auditBuilder().status(AuditEventStatus.FAILURE)
                        .error(new AuditErrorDto(AuditErrorCategory.SYSTEM, "X", null, NULL_CHARACTER_KEY, null)).build(),
                "error.details has a key with a null character");
    }

    @Test
    void rejectsOnlyNestingDeeperThanTheLimit() {
        AuditEventDto atLimit = TestEvents.auditBuilder().metadata(nested(StorableRules.MAX_DEPTH)).build();

        assertThat(auditRules.evaluate(atLimit, TestEvents.NOW).isAccepted()).isTrue();
        assertRejected(TestEvents.auditBuilder().metadata(nested(StorableRules.MAX_DEPTH + 1)).build(),
                "metadata is nested deeper than 90 levels");
    }

    @Test
    void rejectsANullChangeEntry() {
        List<AuditChangeDto> changes = new ArrayList<>();
        changes.add(null);

        assertRejected(TestEvents.auditBuilder().changes(changes).build(), "changes[0] is null");
    }

    @Test
    void rejectsADateThatCannotBeStored() {
        assertRejected(TestEvents.auditBuilder().occurredAt(Instant.MIN).build(), "occurredAt is out of range");
    }

    @Test
    void checksAccessEventsToo() {
        AccessEventMessage base = TestEvents.access("SUCCESS", null);
        AccessEventMessage event = new AccessEventMessage(base.eventId(), 1, base.sourceService(), base.environment(),
                base.eventType(), base.status(), base.orgId(), base.actor(), null, null, null, null, null, null,
                NULL_CHARACTER_KEY, null, base.traceId(), base.occurredAt());

        ValidationResult result = new AccessEventRules(TestEvents.POLICY).evaluate(event, TestEvents.NOW);

        assertThat(result.rejectReason()).isEqualTo(DeadLetterReason.VALIDATION);
        assertThat(result.problems()).containsExactly("metadata has a key with a null character");
    }

    private void assertRejected(AuditEventDto event, String problem) {
        ValidationResult result = auditRules.evaluate(event, TestEvents.NOW);
        assertThat(result.rejectReason()).isEqualTo(DeadLetterReason.VALIDATION);
        assertThat(result.problems()).containsExactly(problem);
    }

    private static Map<String, Object> nested(int levels) {
        Map<String, Object> value = Map.of("k", 1);
        for (int i = 1; i < levels; i++) {
            value = Map.of("k", value);
        }
        return value;
    }
}

package com.apargo.services.audit.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.apargo.platform.contract.audit.AuditEntityDto;

class ActivityTitlesTest {

    @Test
    void putsTheEntityNameBetweenSubjectAndVerb() {
        assertThat(ActivityTitles.of("CAMPAIGN_COMPLETED", new AuditEntityDto("CAMPAIGN", "1", "Diwali Sale")))
                .isEqualTo("Campaign \"Diwali Sale\" completed");
        assertThat(ActivityTitles.of("TEMPLATE_REJECTED", new AuditEntityDto("TEMPLATE", "2", "promo_v2")))
                .isEqualTo("Template \"promo_v2\" rejected");
    }

    @Test
    void leavesTheNameOutWhenThereIsNone() {
        assertThat(ActivityTitles.of("TEAM_MEMBER_ADDED", new AuditEntityDto("TEAM_MEMBER", "t:1", null)))
                .isEqualTo("Team member added");
        assertThat(ActivityTitles.of("MESSAGING_SETTINGS_UPDATED", null)).isEqualTo("Messaging settings updated");
        assertThat(ActivityTitles.of("CAMPAIGN_PAUSED", new AuditEntityDto("CAMPAIGN", "1", "  ")))
                .isEqualTo("Campaign paused");
    }

    @Test
    void humanizesAnEventTypeWithoutAPhrase() {
        assertThat(ActivityTitles.of("SEGMENT_CREATED", new AuditEntityDto("SEGMENT", "9", "VIP")))
                .isEqualTo("Segment created: VIP");
        assertThat(ActivityTitles.of("SEGMENT_CREATED", null)).isEqualTo("Segment created");
    }

    @Test
    void shortensVeryLongNames() {
        String title = ActivityTitles.of("CAMPAIGN_STARTED", new AuditEntityDto("CAMPAIGN", "1", "x".repeat(500)));
        assertThat(title).hasSizeLessThan(ActivityTitles.MAX_NAME_LENGTH + 40).contains("...");
    }
}

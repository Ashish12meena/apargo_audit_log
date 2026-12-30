package com.apargo.services.audit.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.apargo.platform.contract.audit.AuditErrorCategory;
import com.apargo.platform.contract.audit.AuditErrorDto;
import com.apargo.platform.contract.audit.AuditEventStatus;
import com.apargo.services.audit.TestEvents;
import com.apargo.services.audit.api.context.RequestContextFilter;
import com.apargo.services.audit.api.context.RequestContextResolver;
import com.apargo.services.audit.api.controller.CrossProjectAuditLogController;
import com.apargo.services.audit.api.error.GlobalExceptionHandler;
import com.apargo.services.audit.application.query.AuditLogFilter;
import com.apargo.services.audit.application.query.AuditLogQueryService;
import com.apargo.services.audit.application.query.AuditStatsService;
import com.apargo.services.audit.application.query.CursorResult;
import com.apargo.services.audit.application.query.OrgScope;
import com.apargo.services.audit.common.constant.ApiHeaders;
import com.apargo.services.audit.domain.mapping.AuditLogFactory;
import com.apargo.services.audit.domain.model.AuditLog;
import com.apargo.services.audit.domain.policy.RetentionPolicy;

/** Which organizations the organization and system routes read, and what each may show. */
class CrossProjectAuditLogControllerTest {

    private static final String ORG = "/api/v1/org/audit-logs";
    private static final String SYSTEM = "/api/v1/system/audit-logs";

    private final AuditLogQueryService queryService = mock(AuditLogQueryService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(queryService.search(any(), any(), any())).thenReturn(new CursorResult<>(List.of(failure()), 20, null));
        mvc = MockMvcBuilders
                .standaloneSetup(new CrossProjectAuditLogController(queryService, mock(AuditStatsService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new RequestContextResolver())
                .addFilters(new RequestContextFilter())
                .build();
    }

    @Test
    void organizationRouteReadsTheCallersOrganization() throws Exception {
        mvc.perform(get(ORG).param("projectId", "798").param("actorType", "USER").header(ApiHeaders.ORG_ID, "5"))
                .andExpect(status().isOk());

        AuditLogFilter filter = searched();
        assertThat(filter.scope()).isEqualTo(new OrgScope(Set.of(5L), false));
        assertThat(filter.projectId()).isEqualTo(798L);
        assertThat(filter.actorType()).isEqualTo("USER");
    }

    @Test
    void organizationRouteReadsTheChildrenTheGatewaySent() throws Exception {
        mvc.perform(get(ORG).header(ApiHeaders.ORG_ID, "5").header(ApiHeaders.ORG_IDS, "5, 9"))
                .andExpect(status().isOk());
        assertThat(searched().scope().orgIds()).containsExactlyInAnyOrder(5L, 9L);
    }

    @Test
    void organizationIdNarrowsButNeverWidens() throws Exception {
        mvc.perform(get(ORG).param("organizationId", "77").header(ApiHeaders.ORG_ID, "5")
                .header(ApiHeaders.ORG_IDS, "5,9")).andExpect(status().isOk());
        assertThat(searched().scope()).isEqualTo(new OrgScope(Set.of(), false));
    }

    @Test
    void organizationRouteNeedsAnOrganizationAndRefusesPlatformData() throws Exception {
        mvc.perform(get(ORG)).andExpect(status().isBadRequest());
        mvc.perform(get(ORG).header(ApiHeaders.ORG_ID, "0")).andExpect(status().isForbidden());
        mvc.perform(get(ORG).header(ApiHeaders.ORG_ID, "5").header(ApiHeaders.ORG_IDS, "5,0"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(queryService);
    }

    @Test
    void errorDetailsAreForSystemUsersOnly() throws Exception {
        mvc.perform(get(ORG).header(ApiHeaders.ORG_ID, "5"))
                .andExpect(jsonPath("$.data.items[0].error.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.data.items[0].error.details").doesNotExist());
        mvc.perform(get(SYSTEM))
                .andExpect(jsonPath("$.data.items[0].error.details.origin").value("A.b(A.java:1)"));
    }

    @Test
    void oneEventOfTheOrganizationHidesErrorDetailsToo() throws Exception {
        when(queryService.get(eq("e1"), eq(OrgScope.of(5L)), isNull())).thenReturn(failure());
        mvc.perform(get(ORG + "/e1").header(ApiHeaders.ORG_ID, "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.error.details").doesNotExist());
    }

    @Test
    void systemRouteReadsEveryOrganizationAndIgnoresTenantHeaders() throws Exception {
        mvc.perform(get(SYSTEM).header(ApiHeaders.ORG_ID, "5")).andExpect(status().isOk());
        assertThat(searched().scope()).isEqualTo(new OrgScope(null, true));
    }

    @Test
    void systemRouteNarrowsToOneOrganizationOrPlatformData() throws Exception {
        mvc.perform(get(SYSTEM).param("organizationId", "0")).andExpect(status().isOk());
        assertThat(searched().scope()).isEqualTo(new OrgScope(Set.of(0L), true));
    }

    private AuditLogFilter searched() {
        ArgumentCaptor<AuditLogFilter> filter = ArgumentCaptor.forClass(AuditLogFilter.class);
        verify(queryService).search(filter.capture(), any(), any());
        return filter.getValue();
    }

    private static AuditLog failure() {
        return new AuditLogFactory(new RetentionPolicy(Duration.ofDays(30), Duration.ofDays(30)))
                .create(TestEvents.auditBuilder().status(AuditEventStatus.FAILURE)
                        .error(new AuditErrorDto(AuditErrorCategory.SYSTEM, "INTERNAL_ERROR", "It failed",
                                Map.of("origin", "A.b(A.java:1)"), TestEvents.TRACE_ID))
                        .build(), TestEvents.NOW);
    }
}

package com.apargo.services.audit.api.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.apargo.services.audit.api.context.CallerOrganizations;
import com.apargo.services.audit.api.context.RequestContext;
import com.apargo.services.audit.api.mapper.ApiViewMapper;
import com.apargo.services.audit.api.request.AuditLogSearchParams;
import com.apargo.services.audit.api.request.AuditStatsParams;
import com.apargo.services.audit.api.request.OrganizationFilterParams;
import com.apargo.services.audit.api.response.AuditLogView;
import com.apargo.services.audit.api.response.AuditStatsView;
import com.apargo.services.audit.application.query.AuditLogQueryService;
import com.apargo.services.audit.application.query.AuditStatsService;
import com.apargo.services.audit.application.query.OrgScope;
import com.apargo.services.audit.common.constant.ApiHeaders;
import com.apargo.services.audit.common.constant.ApiPaths;
import com.apargo.services.audit.common.response.ApiResponse;
import com.apargo.services.audit.common.response.CursorPage;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Audit logs across projects. {@code /org/**} covers the organizations the gateway sent
 * ({@link CallerOrganizations}); {@code /system/**} covers every organization and platform-level events, and
 * reads no tenant header. Who may call them is decided at the gateway.
 */
@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@ConditionalOnProperty(prefix = "audit.roles", name = "api", havingValue = "true", matchIfMissing = true)
@Tag(name = "Audit logs across projects")
public class CrossProjectAuditLogController {

    private static final String LIST_FETCHED = "Audit logs fetched successfully";
    private static final String ONE_FETCHED = "Audit log fetched successfully";
    private static final String STATS_FETCHED = "Audit stats fetched successfully";

    private final AuditLogQueryService queryService;
    private final AuditStatsService statsService;

    public CrossProjectAuditLogController(AuditLogQueryService queryService, AuditStatsService statsService) {
        this.queryService = queryService;
        this.statsService = statsService;
    }

    // ---- organization --------------------------------------------------------------------------

    @GetMapping(ApiPaths.ORG_AUDIT_LOGS)
    @Operation(summary = "Search the audit logs of the organization, all projects",
            description = "An organizationId or projectId outside the organization gives no items.")
    public ApiResponse<CursorPage<AuditLogView>> searchOrganization(RequestContext context,
            @RequestHeader(name = ApiHeaders.ORG_IDS, required = false) String orgIds,
            @ParameterObject OrganizationFilterParams narrow, @ParameterObject AuditLogSearchParams params) {
        OrgScope scope = OrgScope.within(CallerOrganizations.from(context, orgIds), narrow.organizationId());
        var result = queryService.search(params.toFilter(scope, narrow.projectId()), params.cursor(), params.size());
        return ApiResponse.ok(ApiViewMapper.toOrganizationAuditPage(result), LIST_FETCHED);
    }

    @GetMapping(ApiPaths.ORG_AUDIT_LOGS + ApiPaths.STATS)
    @Operation(summary = "Grouped audit counts of the organization")
    public ApiResponse<AuditStatsView> organizationStats(RequestContext context,
            @RequestHeader(name = ApiHeaders.ORG_IDS, required = false) String orgIds,
            @ParameterObject OrganizationFilterParams narrow, @ParameterObject AuditStatsParams params) {
        OrgScope scope = OrgScope.within(CallerOrganizations.from(context, orgIds), narrow.organizationId());
        return stats(scope, narrow.projectId(), params);
    }

    @GetMapping(ApiPaths.ORG_AUDIT_LOGS + ApiPaths.BY_EVENT_ID)
    @Operation(summary = "Get one audit log of the organization")
    public ApiResponse<AuditLogView> getOrganization(RequestContext context,
            @RequestHeader(name = ApiHeaders.ORG_IDS, required = false) String orgIds, @PathVariable String eventId) {
        OrgScope scope = OrgScope.within(CallerOrganizations.from(context, orgIds), null);
        return ApiResponse.ok(ApiViewMapper.toOrganizationView(queryService.get(eventId, scope, null)), ONE_FETCHED);
    }

    // ---- system --------------------------------------------------------------------------------

    @GetMapping(ApiPaths.SYSTEM_AUDIT_LOGS)
    @Operation(summary = "Search the audit logs of every organization",
            description = "organizationId 0 = platform-level events, which belong to no organization.")
    public ApiResponse<CursorPage<AuditLogView>> searchSystem(@ParameterObject OrganizationFilterParams narrow,
            @ParameterObject AuditLogSearchParams params) {
        OrgScope scope = OrgScope.system(narrow.organizationId());
        var result = queryService.search(params.toFilter(scope, narrow.projectId()), params.cursor(), params.size());
        return ApiResponse.ok(ApiViewMapper.toAuditPage(result), LIST_FETCHED);
    }

    @GetMapping(ApiPaths.SYSTEM_AUDIT_LOGS + ApiPaths.STATS)
    @Operation(summary = "Grouped audit counts of every organization")
    public ApiResponse<AuditStatsView> systemStats(@ParameterObject OrganizationFilterParams narrow,
            @ParameterObject AuditStatsParams params) {
        return stats(OrgScope.system(narrow.organizationId()), narrow.projectId(), params);
    }

    @GetMapping(ApiPaths.SYSTEM_AUDIT_LOGS + ApiPaths.BY_EVENT_ID)
    @Operation(summary = "Get one audit log of any organization")
    public ApiResponse<AuditLogView> getSystem(@PathVariable String eventId) {
        return ApiResponse.ok(ApiViewMapper.toView(queryService.get(eventId, OrgScope.system(null), null)),
                ONE_FETCHED);
    }

    private ApiResponse<AuditStatsView> stats(OrgScope scope, Long projectId, AuditStatsParams params) {
        var result = statsService.stats(scope, projectId, params.from(), params.to(), params.groupBy(),
                params.bucket());
        return ApiResponse.ok(ApiViewMapper.toView(result), STATS_FETCHED);
    }
}

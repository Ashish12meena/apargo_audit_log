package com.apargo.services.audit.api.request;

/**
 * Filters of the organization and system routes. They narrow what the caller may already see and never
 * widen it.
 */
public record OrganizationFilterParams(Long organizationId, Long projectId) {
}

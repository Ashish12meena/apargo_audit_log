package com.apargo.services.audit.api.request;

/**
 * Query parameters of the activity feed. Scope comes from {@code X-Org-Id} / {@code X-Project-Id}.
 *
 * @param cursor {@code nextCursor} of the previous page; omit for the first page
 * @param size   1 to the max page size; default page size when omitted
 */
public record ActivityParams(String cursor, Integer size) {
}

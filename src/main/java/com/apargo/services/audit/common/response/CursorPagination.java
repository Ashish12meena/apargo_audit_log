package com.apargo.services.audit.common.response;

/** Cursor paging details. There is no total: counting large event logs is too expensive. */
public record CursorPagination(int size, String nextCursor, boolean hasNext) {
}

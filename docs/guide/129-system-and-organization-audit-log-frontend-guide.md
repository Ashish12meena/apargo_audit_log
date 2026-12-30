# Audit log (system and organization)

**For:** the frontend developer. **Status:** ready, not on dev yet. **Date:** 2026-12-30.

| Page | API | Shows | Headers | Who can call it |
|---|---|---|---|---|
| System | `GET /api/v1/system/audit-logs` | Every organization | `Authorization` | `system.audit.view` |
| Organization | `GET /api/v1/org/audit-logs` | All projects of the organization | `Authorization`, `X-Org-Id` | `organization.audit.view` |

Do not send `X-Project-Id`. Both take the same parameters and give the same answer.

## 1. List

```
GET /api/v1/org/audit-logs?actorType=USER&projectId=798&size=20
```

**Send `actorType=USER` by default.** Most events come from background jobs, not from people.

| Parameter | Value |
|---|---|
| `organizationId`, `projectId` | One organization or project |
| `actorType` | `USER`, `SERVICE` or `SYSTEM` |
| `actorId` | The user id |
| `module` | `MESSAGING`, `CONTACT`, `TEMPLATE`, `WABA`, `STORAGE` |
| `eventType` | For example `CONTACT_CREATED` |
| `status` | `SUCCESS` or `FAILURE` |
| `entityType`, `entityId` | The changed record; `entityId` needs `entityType` |
| `from`, `to` | Date and time, for example `2026-12-01T00:00:00Z`. Default the last 7 days, at most 31 days. `to` is not included |
| `size` | 1 to 100 (default 20) |
| `cursor` | `nextCursor` of the previous page |

All are optional and are sent as normal query parameters.

```json
{
  "items": [
    {
      "eventId": "01a2c6a9-9bd4-72d0-9c2b-d1dd6082fed2",
      "module": "CONTACT", "eventType": "CONTACT_CREATED", "status": "SUCCESS",
      "orgId": 5, "projectId": 798,
      "actor": { "type": "USER", "id": "940" },
      "entity": { "type": "CONTACT", "id": "7f1c", "name": "Priya" },
      "changes": [ { "field": "status", "oldValue": "NEW", "newValue": "ACTIVE" } ],
      "metadata": {},
      "channel": "WEB", "sourceService": "contact-service",
      "occurredAt": "2026-12-30T11:15:33.972Z", "recordedAt": "2026-12-30T11:15:34.011Z"
    }
  ],
  "pagination": { "size": 20, "nextCursor": "djE6MTc5ODYy…", "hasNext": true }
}
```

This is `data` of the normal answer.

- **Paging:** newest first, with "next" or "load more". There are no page numbers or totals. Send `nextCursor` as `cursor` while `hasNext` is `true`, and start again without it when a filter changes.
- **Names:** organizations, projects and usually users come as ids. Show `actor.name` when it is there.
- `projectId`, `entity`, `ip`, `userAgent`, `channel`, `requestId`, `traceId` and `error` can be missing.
- A failed event has `error`: `{ "category", "code", "message" }`.
- On the system page, `orgId` 0 is a platform event that belongs to no organization. `organizationId=0` shows only those.
- On the organization page, an organization or project that is not the user's own gives 200 with no items.
- There is no text search.

## 2. One event

`GET /api/v1/system/audit-logs/{eventId}` or `GET /api/v1/org/audit-logs/{eventId}`: the same fields as one item. Unknown id: 404 `AUDIT_LOG_NOT_FOUND`.

## 3. Counts

`GET /api/v1/system/audit-logs/stats` or `GET /api/v1/org/audit-logs/stats`

| Parameter | Value |
|---|---|
| `groupBy` | Required. One or two of `module`, `eventType`, `status`, `actorType`, `projectId`, `orgId`, `channel`, `sourceService`, with a comma |
| `bucket` | `hour` or `day` (UTC) |
| `organizationId`, `projectId`, `from`, `to` | As in the list |

```json
{
  "from": "2026-12-23T00:00:00Z", "to": "2026-12-30T00:00:00Z", "groupBy": ["module"],
  "totalEvents": 125, "truncated": false,
  "results": [ { "dimensions": { "module": "MESSAGING" }, "count": 98 } ]
}
```

## 4. Errors

| HTTP | When |
|---|---|
| 403 | The user does not have the permission |
| 422 `VALIDATION_FAILED` | A wrong value, or more than 31 days; `errors[]` names the field |
| 504 `TIMEOUT` | The search took too long; use a shorter range or more filters |

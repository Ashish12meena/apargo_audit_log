# Audit service: writing and reading audit logs and access logs

**For:** the Node developer (auth, organization and the other Node services). **Status:** live on dev.
**Date:** 2026-12-22.

The audit service stores two logs. Node services write to them through Kafka and read them over HTTP.

| Log | What goes in | Who writes |
|---|---|---|
| **Audit log** | What someone did: a member invited, a role changed, a project deleted, a credential added | Any service |
| **Access log** | Sign-in activity: login, failed login, token refresh, logout, access denied | Auth service only |

Nothing from the Node services arrives yet. The Java services already write audit events.

---

## 1. How to send an event

Publish one Kafka record per event, **after** the change is saved.

| | Dev value |
|---|---|
| Kafka | `146.88.24.123:9092` |
| Audit topic | `apargo.audit.events` |
| Access topic | `apargo.access.events` (auth service only) |
| Record key | the `eventId` |
| Record value | the event as UTF-8 JSON, camelCase |
| Record headers (optional) | `eventId`, `eventType`, `schemaVersion` (`1`), `sourceService`, `traceparent` |
| Producer | `acks=all`, idempotent producer on |

Three rules matter most:

- **`eventId` is a UUIDv7**, made once when you build the event. Reuse the same id when you retry, and the
  audit service stores it only once. In Node: `import { v7 as uuidv7 } from 'uuid'` (uuid 10 or newer).
- **`environment` is `development` on dev.** An event with another value is rejected.
- **Never** put a password, token, OTP, API key, secret or stack trace in any field.

An event that breaks a rule in section 4 is not stored. Kafka buffers events when the audit service is down,
so nothing is lost.

---

## 2. Audit event

```json
{
  "eventId": "0193f0c2-6d1e-7a3b-9c4d-5e6f7a8b9c0d",
  "schemaVersion": 1,
  "sourceService": "organization-service",
  "environment": "development",
  "module": "ORGANIZATION",
  "eventType": "MEMBER_ROLE_CHANGED",
  "status": "SUCCESS",
  "orgId": 5,
  "projectId": 798,
  "actor": { "type": "USER", "id": "940", "name": "Rahul Sharma" },
  "entity": { "type": "MEMBER", "id": "1203", "name": "priya@example.com" },
  "changes": [ { "field": "role", "oldValue": "AGENT", "newValue": "MANAGER" } ],
  "metadata": { "roleId": 12 },
  "channel": "WEB",
  "requestId": "3f2a9c1e-…",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "ip": "203.0.113.7",
  "userAgent": "Mozilla/5.0 …",
  "occurredAt": "2026-12-22T10:15:30Z"
}
```

| Field | Required | Value |
|---|---|---|
| `eventId` | yes | UUIDv7 |
| `schemaVersion` | yes | `1` |
| `sourceService` | yes | Your service's fixed name, for example `auth-service` or `organization-service`. Up to 100 characters |
| `environment` | yes | `development` on dev |
| `module` | yes | Upper snake case, for example `AUTH`, `ORGANIZATION`, `PROJECT`, `TEAM`, `CREDENTIAL` |
| `eventType` | yes | `<THING>_<PAST_VERB>` in upper snake case, at least two words: `MEMBER_INVITED`, `ROLE_UPDATED`, `PROJECT_DELETED` |
| `status` | yes | `SUCCESS` or `FAILURE` |
| `orgId` | yes | The organization. `0` for platform-level actions that belong to no organization |
| `projectId` | when there is one | The project |
| `actor` | yes | Who did it. `type`: `USER` (id = user id), `SERVICE` (id = service name) or `SYSTEM` (id = job name). `name` when you have it |
| `entity` | when the event is about one record | `type` (upper snake case), `id`, `name` at the time. Leave it out for bulk actions |
| `changes` | send `[]` when none | Changed fields: `field`, `oldValue`, `newValue`. Plain values only (text, number, boolean); at most 100 |
| `metadata` | send `{}` when none | A few extra ids or values |
| `error` | on `FAILURE` | `category` (`VALIDATION`, `BUSINESS`, `AUTHENTICATION`, `AUTHORIZATION`, `EXTERNAL_SERVICE`, `SYSTEM`), `code` (your error code), `message` (safe for users) |
| `channel` | no | `WEB`, `API`, `MOBILE` or `WORKER` |
| `requestId` | no | The request's `X-Request-Id` |
| `traceId` | no, but please send | 32 lowercase hex characters: the middle part of the incoming `traceparent` header (`00-<traceId>-<spanId>-01`). Without one, make 32 random hex characters |
| `ip`, `userAgent` | no | The client's |
| `occurredAt` | yes | When it happened, ISO-8601 UTC. At most 24 hours in the future |

One event is at most **64 KB**.

---

## 3. Access event (auth service only)

```json
{
  "eventId": "0193f0c2-7a10-7b2c-8d3e-4f5a6b7c8d9e",
  "schemaVersion": 1,
  "sourceService": "auth-service",
  "environment": "development",
  "eventType": "LOGIN_FAILED",
  "status": "FAILURE",
  "orgId": 5,
  "actor": { "type": "USER", "id": "940", "name": "Rahul Sharma", "email": "rahul@example.com" },
  "authMethod": "PASSWORD",
  "failureCode": "INVALID_CREDENTIALS",
  "requestId": "9b1d…",
  "traceId": "0af7651916cd43dd8448eb211c80319c",
  "ip": "203.0.113.7",
  "userAgent": "Mozilla/5.0 …",
  "occurredAt": "2026-12-22T10:15:30Z"
}
```

| Field | Required | Value |
|---|---|---|
| `eventId`, `schemaVersion`, `sourceService`, `environment`, `occurredAt` | yes | As in the audit event |
| `eventType` | yes | `LOGIN_SUCCEEDED`, `LOGIN_FAILED`, `TOKEN_REFRESHED`, `LOGGED_OUT`, `ACCESS_DENIED`. Others in the same form are fine, for example `TWO_FACTOR_VERIFIED`, `PASSWORD_RESET_REQUESTED` |
| `status` | yes | `SUCCESS` or `FAILURE` |
| `orgId` | when the user belongs to one | The organization |
| `actor` | yes | `type` (`USER`), plus `id`, `name`, `email` once the user is identified |
| `failureCode` | on `FAILURE` | Your error code, for example `INVALID_CREDENTIALS`, `ACCOUNT_LOCKED`, `TOKEN_EXPIRED` |
| `authMethod` | no | For example `PASSWORD`, `GOOGLE`, `TWO_FACTOR` |
| `traceId` | please send | As in the audit event |
| `requestId`, `ip`, `userAgent`, `country`, `resource`, `metadata` | no | `resource` is the path or thing that was refused, for `ACCESS_DENIED` |

On a failed login where the user was **not** found, leave `actor.id` and `actor.email` out. **Never send
what was typed** in the login box: it is often a password typed into the wrong field.

---

## 4. Events that are not stored

| Problem | Example |
|---|---|
| `eventId` is not a UUIDv7 | a UUIDv4, or a number |
| `environment` is not `development` on dev | `dev`, `local`, `production` |
| `schemaVersion` is not `1` | missing, or `2` |
| `eventType` is not upper snake case with at least two words | `memberInvited`, `INVITE` |
| `module` or `status` is not upper snake case | `organization` |
| `orgId` is negative, or missing on an audit event | |
| `actor.type` is missing | |
| `occurredAt` is missing, or more than 24 hours ahead | |
| More than 100 `changes`, or the event is larger than 64 KB | |
| The value is not valid JSON | |

Tell us if you think an event was refused, and we will look up the reason.

---

## 5. Reading the logs

### From the panel, through the gateway

Base URL (dev) `http://146.88.24.123:8085`, with the user's `Authorization`, `x-org-id` and `x-project-id`.
The gateway limits every answer to that project.

| API | Permission | What |
|---|---|---|
| `GET /api/v1/audit-logs` | `project.audit_log.view` | Search, newest first |
| `GET /api/v1/audit-logs/{eventId}` | `project.audit_log.view` | One event |
| `GET /api/v1/audit-logs/stats` | `project.audit_log.view` | Counts grouped by up to two fields |
| `GET /api/v1/audit-logs/activity` | `project.dashboard.view` | Dashboard "recent activity": successful events with a ready-made `title` |

Access logs are not open through the gateway yet: they cover the whole organization, so they need an
organization-level permission first.

### From a Node service, directly

Base URL (dev) `http://146.88.24.123:8070`. These read any organization, so they are for backend use only.

| Header | Value |
|---|---|
| `X-Internal-Api-Key` | the audit internal key (we send it to you privately) |
| `X-Internal-Caller` | your service name, for example `auth-service` |
| `X-Org-Id` | the organization to search; leave it out only together with `traceId` (or `actorId` for access logs) |

| API | What |
|---|---|
| `GET /internal/v1/audit-logs` | Search audit logs |
| `GET /internal/v1/audit-logs/{eventId}` | One audit event |
| `GET /internal/v1/audit-logs/trace/{traceId}` | Every audit event of one request, across all services |
| `GET /internal/v1/access-logs` | Search access logs |
| `GET /internal/v1/access-logs/{eventId}` | One access event |

### Search parameters

| Param | Value |
|---|---|
| `from`, `to` | ISO-8601. Default the last 7 days, at most 31 days. `from` included, `to` not |
| `module`, `eventType`, `entityType` | Upper snake case. `entityId` needs `entityType` |
| `status` | `SUCCESS` or `FAILURE` |
| `actorId`, `sourceService`, `traceId`, `errorCode`, `channel` | Exact match |
| `size` | 1 to 100, default 20 |
| `cursor` | `nextCursor` of the previous page; leave it out for the first page |

Access logs take `eventType`, `status`, `actorId`, `traceId`, `from`, `to`, `size`, `cursor`.

Answers are inside `data` of `{ success, status, code, message, data, errors, meta }`. Lists come as
`{ items: [...], pagination: { size, nextCursor, hasNext } }`. There are no page numbers or totals; keep
asking with `cursor` while `hasNext` is `true`.

```
GET /internal/v1/audit-logs?sourceService=organization-service&eventType=MEMBER_ROLE_CHANGED&size=20
```

---

## 6. Check that your events arrive

Events show up a few seconds after you publish them.

```bash
curl -s 'http://146.88.24.123:8070/internal/v1/audit-logs?sourceService=organization-service&size=5' \
  -H 'X-Internal-Api-Key: <key>' -H 'X-Internal-Caller: organization-service' -H 'X-Org-Id: 5'

curl -s 'http://146.88.24.123:8070/internal/v1/access-logs?size=5' \
  -H 'X-Internal-Api-Key: <key>' -H 'X-Internal-Caller: auth-service' -H 'X-Org-Id: 5'
```

For testing on dev, use organization 5, project 798.

**Not the same as `auth-access-events`:** the gateway's `auth-access-events` topic (guide 08, R16) is for
clearing the gateway's permission cache when access changes. Sign-in logs go to `apargo.access.events`.

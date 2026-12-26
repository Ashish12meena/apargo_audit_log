# audit-service

Central store for the platform's **audit logs** (business changes) and **access logs** (sign-ins,
access decisions). Services publish events to Kafka; this service validates them, writes them to
MongoDB in batches, serves tenant-scoped read APIs, and can move old data to cold storage.

- Architecture, schema, indexes, retention: [`ARCHITECTURE.md`](src/main/resources/docs/ARCHITECTURE.md)
- HTTP API (headers, endpoints, paging, errors): [`api.md`](src/main/resources/docs/api.md)
- Rules for changing this service: [`rules.md`](src/main/resources/docs/rules.md)
- Decisions and open items: [`MEMORY.md`](src/main/resources/docs/MEMORY.md)
- For the Node services, how to send and read logs: [guide 111](docs/guide/111-audit-and-access-logs-node-guide.md)

## Requirements

- Java 21, Maven 3.9+
- MongoDB 6.0+ (writes use `w: majority, j: true`; a replica set in shared environments)
- Kafka 3.x
- Eureka: optional locally (`EUREKA_ENABLED=false`)

## Run locally

**Set `AUDIT_MONGO_WRITE_URI` first.** Without it the service uses the shared database named in
`application.yml`, creates its collections there and starts consuming events into it.

```bash
docker run -d --name audit-mongo -p 27017:27017 mongo:7.0 --replSet rs0
docker exec audit-mongo mongosh --quiet --eval "rs.initiate({_id:'rs0',members:[{_id:0,host:'localhost:27017'}]})"

cat > .env <<'ENV'
AUDIT_MONGO_WRITE_URI=mongodb://localhost:27017/?replicaSet=rs0
EUREKA_ENABLED=false
AUDIT_ROLE_CONSUMER=false
ENV

mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

`AUDIT_ROLE_CONSUMER=false` keeps a local instance out of the shared Kafka consumer group, where it
would take events away from the deployed service. To test ingestion, turn it on and set
`KAFKA_BOOTSTRAP_SERVERS` to your own broker.

The `dev` profile sets the internal API key to `dev-internal-key` and logs at `DEBUG`. Try it:

```bash
curl -s localhost:8070/api/v1/audit-logs -H 'X-Org-Id: 1001'
curl -s localhost:8070/actuator/health
```

## Build and test

```bash
mvn clean verify            # unit tests; no database, broker or Docker needed
mvn clean verify -Pit       # + pipeline test with real Kafka and MongoDB; needs Docker
```

## Configuration

Values are read, highest first, from: real environment variables, `./.env` (this service's own
settings and secrets), `../platform.env` (shared infrastructure addresses for all services), then the
defaults in `application.yml`. `.env.example` lists every variable.

Set these in every shared environment:

| Variable | Why |
|---|---|
| `AUDIT_MONGO_WRITE_URI` | The log store. The default is not safe to rely on. |
| `AUDIT_INTERNAL_API_KEY` | Guards `/internal/**`. The default is committed in this repository. |
| `EUREKA_PASSWORD` | Registration is refused without it; the same password as eureka-server's. |
| `AUDIT_ENVIRONMENT` | `development` (default), `staging` or `production`. Events from any other environment are dead-lettered. |

Others worth knowing:

| Variable | Default | Meaning |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | none | `dev` locally, `prod` for staging/production |
| `AUDIT_MONGO_READ_URI` | the write URI | Separate read-only user |
| `AUDIT_TOPIC` / `ACCESS_TOPIC` | `apargo.audit.events` / `apargo.access.events` | Must match what the producers publish to |
| `AUDIT_HOT_DAYS` / `ACCESS_HOT_DAYS` | `30` / `30` | Days a document stays in MongoDB before it may be archived |
| `AUDIT_ROLE_CONSUMER` / `_API` / `_ARCHIVER` | `true` / `true` / `false` | Which parts this instance runs |
| `AUDIT_ARCHIVE_STORE` | `NONE` | `NONE` never deletes anything, so data is kept for ever; `LOCAL` is for dev/tests |
| `AUDIT_INTERNAL_ALLOWED_CALLERS` | `*` | Caller names allowed on `/internal/**`; `*` = any caller with the key |
| `AUDIT_MONGO_SERVER_SELECTION_TIMEOUT` | `5s` | How long an operation waits when no MongoDB server is reachable |
| `AUDIT_CORS_ALLOWED_ORIGINS` | `CORS_ALLOWED_ORIGINS`, else `*` | Browser origins, comma-separated |
| `AUDIT_MONGO_MANAGE_SCHEMA` | `true` | Create collections, validators and indexes at startup |

Outside `development`, startup logs an `audit_config_warning` when Kafka or MongoDB points at
localhost or the internal API key is still the default.

## Roles

One artifact, three roles, switched by configuration:

| Role | Does | Scale by |
|---|---|---|
| consumer | Kafka → MongoDB ingestion, DLQ | Partitions and consumer instances (threads ≤ partitions) |
| api | `/api/v1/**`, `/internal/v1/**` | Instances behind the gateway |
| archiver | Scheduled export → verify → delete | One active at a time (MongoDB lease lock) |

Small deployments run consumer and api in one process; split them when load differs.

## Database

`src/main/resources/db/`:

- `mongo/*.json`: the runtime definition of each collection (validator + indexes), applied at startup.
- `audit_schema.sql`: the same collections as MySQL tables, for documentation, reporting exports and
  analysis. It is never run by the service.

With `AUDIT_MONGO_MANAGE_SCHEMA=true` the writer user needs `createCollection`, `createIndex` and
`collMod` on the `audit` database. With `false`, create the collections, validators and indexes by hand
from `mongo/*.json`. Least-privilege users:

- writer: `insert`, `find` on `audit_logs`, `access_logs`; `find`, `insert`, `update` on `job_locks`
- reader: `find` on `audit_logs`, `access_logs`
- archiver (if split out): `find`, `remove` on the log collections; `insert`, `update` on `archive_manifests`, `job_locks`

## Operations

- **Port:** `8070` (`AUDIT_SERVICE_PORT` in `platform.env`, or `SERVER_PORT`).
- **Health:** `/actuator/health/liveness`, `/actuator/health/readiness` (includes MongoDB).
- **Metrics:** `/actuator/prometheus`. Alert on consumer lag, `audit_consumer_circuit_open == 1`,
  any `audit_ingest_dead_letters_total` increase in production, and archiver failures.
- **Logs:** systemd unit `java-apargo-audit.service`. Request lines carry the request, trace and
  organization ids; ingestion problems are logged as `ingest_dead_lettered`, `ingest_batch_retry` and
  `ingest_contract_violation`.
- **Deploy:** a push to `main` runs `.github/workflows/deploy.yml`. It pulls on the server, runs
  `mvn clean install` (tests included) and restarts the unit.
- **Dead letters:** `<topic>.dlq` keeps the original key, value and headers plus `x-dlq-*`
  headers (reason, detail, original topic/partition/offset). Fix the producer (or upgrade this
  service's contract copy), then publish the records to the source topic again; ingestion is
  idempotent on `eventId`.
- **Kafka retention** of the main topics must stay shorter than the hot window (default 7 d < 30 d)
  once archiving is on, so a redelivered event always meets its original in MongoDB and is
  de-duplicated.

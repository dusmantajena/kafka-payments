# Payments - Kafka Microservices

Java 25 · Spring Boot 4.1 · Apache Kafka 4 (KRaft, 3 brokers) · Kafka Streams · PostgreSQL · SSE

A banking-style payment flow: payments are accepted over REST, checked for fraud by a Kafka Streams app, and pushed to a live dashboard as APPROVED or FLAGGED.

## Architecture

```
            REST                       Kafka                         Kafka Streams                  Kafka                              SSE
client ─────────► payment-service ──► payment.initiated ──► fraud-service ──► payment.approved ──► notification-service ──► Live dashboard
                  (PostgreSQL)                              (60s window,       payment.flagged
                                                             state store)
```

## What's implemented

**Cluster**
- 3-node KRaft cluster (no ZooKeeper), `replication.factor=3`, `min.insync.replicas=2`
- Broker auto topic creation disabled; each service creates the topics it owns with `TopicBuilder`
- Kafka UI at http://localhost:8080

**payment-service (:8081) - producer**
- `POST /payments`, `GET /payments/{id}` with Bean Validation and RFC 9457 `ProblemDetail` errors
- Pessimistic lock (`SELECT ... FOR UPDATE`) on the account to prevent concurrent overdraft
- Key = `accountId`, so all events for one account go to one partition and stay in order
- Idempotent producer, `acks=all`, `linger.ms` batching, `lz4` compression
- Headers: `correlationId`, `eventType`, `source`
- Async send with callback logging partition and offset
- Publishes only after the DB commit (`@TransactionalEventListener(AFTER_COMMIT)`)
- Correlation ID filter (MDC and `X-Correlation-Id` response header) carried into Kafka headers

**fraud-service (:8082) - Kafka Streams**
- Reads `payment.initiated`, writes `payment.approved` or `payment.flagged`
- Velocity rule: more than 3 payments per account in a 60-second tumbling window → FLAGGED (`VELOCITY`)
- High-value rule: a single payment of 1000.00 or more → FLAGGED (`HIGH_VALUE`)
- Windowed aggregation into a RocksDB state store (`payment-velocity-store`), backed by a changelog topic
- `processing.guarantee=exactly_once_v2`: read, state update and write commit atomically
- `split()` branching by decision, Processor API step to set the `eventType` header
- Custom Jackson 3 `Serde`; unreadable messages are logged and skipped
- Topology printed at startup; failed stream threads are replaced automatically
- `TopologyTestDriver` unit tests for both rules

**notification-service (:8083) - consumer**
- One `@KafkaListener` on `payment.approved` and `payment.flagged`, routed by the `eventType` header
- `live-feed-group` with `concurrency=3` (one thread per partition)
- `isolation.level=read_committed`, so it never sees records from aborted transactions
- `ErrorHandlingDeserializer` wrapping the Jackson 3 JSON deserializer (poison-pill safe)
- Pushes each decision to browsers over Server-Sent Events, at http://localhost:8083

## Repository structure

Each service is a standalone Spring Boot project with its own `pom.xml`, `Dockerfile`, `.env.example` and `.gitignore`.

```
kafka-payments/
├── payment-service/
├── fraud-service/
├── notification-service/
├── docker-compose.yml       Kafka x3, Kafka UI, PostgreSQL
├── .env.example             Postgres credentials for docker compose
├── infra/postgres/init.sql
├── postman/
└── README.md
```

## Run it

1. Start the infrastructure:
   ```bash
   cp .env.example .env        # then set POSTGRES_PASSWORD
   docker compose up -d
   docker compose ps           # wait until all are Up
   ```
2. In IntelliJ (JDK 25), open and run each service in its own window, in this order:
   1. `payment-service` → `PaymentServiceApplication` (creates `payment.initiated`, seeds ACC-1001, ACC-1002, ACC-1003)
   2. `fraud-service` → `FraudServiceApplication` (creates `payment.approved` and `payment.flagged`)
   3. `notification-service` → `NotificationServiceApplication`
3. Open http://localhost:8083 for the live dashboard and http://localhost:8080 for Kafka UI.

## Postman

Import `postman/kafka-payments.postman_collection.json` (File → Import):
1. **Happy path:** create a payment, then fetch it
2. **Ordering by key:** 3 payments for ACC-1002 that land on the same partition
3. **Error handling:** 400 validation, 422 insufficient funds, 422 currency mismatch, 404s
4. **Fraud detection:** 4 quick payments for ACC-1001 (the 4th is FLAGGED for velocity), then a £1500 payment (FLAGGED for high value). Run this folder on its own.
5. **Operations:** health checks and the SSE client count

The dashboard's **Burst** button also sends 4 payments in 2 seconds for the selected account.

## Ports

| Component | Port |
|---|---|
| Kafka brokers | 9092, 9094, 9096 |
| Kafka UI | 8080 |
| payment-service | 8081 |
| fraud-service | 8082 |
| notification-service | 8083 |
| PostgreSQL | 5433 on host → 5432 in container (credentials from `.env`) |

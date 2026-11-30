# Payments - Kafka Microservices

Java 25 · Spring Boot 4.1 · Apache Kafka 4 (KRaft, 3 brokers) · Kafka Streams · PostgreSQL · SSE

A banking-style payment flow: payments are accepted over REST, checked for fraud by a Kafka Streams app, and turned into SMS, email and live dashboard notifications.

## Architecture

```
            REST                       Kafka                         Kafka Streams                  Kafka                              SSE
client ─────────► payment-service ──► payment.initiated ──► fraud-service ──► payment.approved ──► notification-service ──► SMS / Email / Live dashboard
                  (PostgreSQL)                              (60s window,       payment.flagged      (sms-group, email-group,
                                                             state store)                            live-feed-group, PostgreSQL)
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

**notification-service (:8083) - consumers**
- Three consumer groups read `payment.approved` and `payment.flagged` independently (fan-out): `sms-group`, `email-group`, `live-feed-group`
- `concurrency=3` per group (one thread per partition); `isolation.level=read_committed`
- Manual offset commits (`AckMode.MANUAL_IMMEDIATE`): the offset is committed only after the notification is sent and logged
- SMS: non-blocking retries with `@RetryableTopic` (1s, 2s, 4s backoff on `-sms-retry-0/1/2` topics), then the `-sms-dlt` dead letter topic and a `@DltHandler`
- Idempotent consumer: `notification_log` table with a unique key on `payment_id + channel`, so a redelivered event never sends a second SMS or email
- Mock SMS gateway fails 30% of the time (transient) and always fails for merchants containing `SMS-DOWN`
- `GET /notifications?accountId=` returns notification history
- `ErrorHandlingDeserializer` wrapping the Jackson 3 JSON deserializer (poison-pill safe)
- Live dashboard over Server-Sent Events at http://localhost:8083: payment decisions plus SMS/email status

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
5. **Operations:** health checks, the SSE client count and notification history

The dashboard's **Burst** button also sends 4 payments in 2 seconds for the selected account.

## Demos

**Retries and dead letter topic.** Click **Pay with SMS provider down** on the dashboard. The SMS shows RETRYING on `-sms-retry-0`, `-1` and `-2`, then FAILED on `payment.approved-sms-dlt`. The email still goes out, because each channel is its own consumer group. Normal payments also show the occasional RETRYING then SENT (30% transient failures).

**No duplicate SMS.** Stop notification-service. In Kafka UI open **Consumers → sms-group → Reset offsets → Earliest** for both topics, then start it again. Every event is redelivered, and the dashboard shows DUPLICATE_SKIPPED instead of new SMS.

**Broker failure.** Run `docker stop kafka-2`. Kafka UI shows 2 brokers and under-replicated partitions, and leaders move to the remaining brokers. Payments, fraud checks and notifications keep working because 2 in-sync replicas still meet `min.insync.replicas=2`. Run `docker start kafka-2` and the replicas catch up.

## Ports

| Component | Port |
|---|---|
| Kafka brokers | 9092, 9094, 9096 |
| Kafka UI | 8080 |
| payment-service | 8081 |
| fraud-service | 8082 |
| notification-service | 8083 |
| PostgreSQL | 5433 on host → 5432 in container (credentials from `.env`) |

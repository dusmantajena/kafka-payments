# Real-time Payments - Kafka Microservices

Java 25 · Spring Boot 4.1 · Apache Kafka 4 (KRaft, 3 brokers) · PostgreSQL · SSE

A banking-style payment flow: payments are accepted over REST, published to Kafka, and pushed to a live dashboard in real time.

## Architecture

```
            REST                        Kafka                                 SSE
client ───────────► payment-service ──► payment.initiated ──► notification-service ──► Live dashboard
                    (PostgreSQL)        (3 partitions × 3 replicas)
```

## What's implemented

**Cluster**
- 3-node KRaft cluster (no ZooKeeper), `replication.factor=3`, `min.insync.replicas=2`
- Broker auto topic creation disabled; topics declared in code with `TopicBuilder`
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
- Virtual threads enabled
- Externalised config (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`) with local defaults

**notification-service (:8083) - consumer**
- `@KafkaListener` in `live-feed-group` with `concurrency=3` (one thread per partition)
- `ErrorHandlingDeserializer` wrapping the Jackson 3 JSON deserializer (poison-pill safe)
- Reads headers, topic, partition and offset
- Pushes each event to browsers over Server-Sent Events, at http://localhost:8083

## Repository structure

Each service is a standalone Spring Boot project with its own `pom.xml`, `Dockerfile`, `.env.example` and `.gitignore`.

```
kafka-payments/
├── payment-service/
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
2. In IntelliJ, open `payment-service` as a project (JDK 25) and run `PaymentServiceApplication`. It creates the `payment.initiated` topic and seeds demo accounts ACC-1001, ACC-1002 and ACC-1003.
3. Open `notification-service` in a new window and run `NotificationServiceApplication`.
4. Open http://localhost:8083 for the live dashboard and http://localhost:8080 for Kafka UI.

## Postman

Import `postman/kafka-payments.postman_collection.json` (File → Import). It contains four folders with assertions on each request:
1. **Happy path:** create a payment, then fetch it (the `paymentId` is chained automatically)
2. **Ordering by key:** 3 payments for ACC-1002 that land on the same partition
3. **Error handling:** 400 validation, 422 insufficient funds, 422 currency mismatch, 404s
4. **Operations:** health checks and the SSE client count

Run the collection with the live page open at http://localhost:8083. In Kafka UI, check topic `payment.initiated` (message keys and headers) and the `live-feed-group` consumer group (lag 0).

## Ports

| Component | Port |
|---|---|
| Kafka brokers | 9092, 9094, 9096 |
| Kafka UI | 8080 |
| payment-service | 8081 |
| notification-service | 8083 |
| PostgreSQL | 5433 on host → 5432 in container (credentials from `.env`) |

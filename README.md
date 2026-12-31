# kafka-payments

Payment microservices: payments are accepted over REST, checked for fraud with Kafka Streams, then sent out as SMS, email and live dashboard notifications (SMS and email are simulated).

Java 25, Spring Boot 4, Apache Kafka 4 (3 brokers), Kafka Streams, PostgreSQL, Docker Compose.

```
client → payment-service → payment.initiated → fraud-service → payment.approved / payment.flagged → notification-service
```

## Services

| Service | Port | What it does |
|---|---|---|
| payment-service | 8081 | Takes payments, locks the account row to prevent overdraft, publishes after the DB commit |
| fraud-service | 8082 | Flags more than 3 payments per account in 60 seconds, or a payment of 1000.00 or more |
| notification-service | 8083 | Sends notifications with retries, a dead letter topic and duplicate protection |

## Run locally

```bash
cp .env.example .env        # set POSTGRES_PASSWORD=payments
docker compose up -d        # Kafka, Kafka UI and PostgreSQL
```

Then start each service from IntelliJ (JDK 25), in this order: payment-service, fraud-service, notification-service.

- Live dashboard: http://localhost:8083
- Kafka UI: http://localhost:8080

## Try it

- **Fraud check:** click **Burst** on the dashboard. It sends 4 quick payments and the 4th is flagged.
- **Retries:** click **Pay with SMS provider down**. The SMS retries 3 times, then goes to the dead letter topic. The email is still sent.
- **Broker failure:** run `docker stop kafka-2`. Payments keep working on the other 2 brokers.

Postman: import `postman/kafka-payments.postman_collection.json`.

## Tests

Run `mvn test` in each service folder. Docker is not needed.

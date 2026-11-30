package com.dj.fraud.stream;

import com.dj.fraud.config.FraudProperties;
import com.dj.fraud.config.TopicNames;
import com.dj.fraud.event.PaymentEvent;
import com.dj.fraud.serde.JsonSerde;
import com.dj.fraud.service.FraudRuleService;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.StreamsConfig;
import org.apache.kafka.streams.TestInputTopic;
import org.apache.kafka.streams.TestOutputTopic;
import org.apache.kafka.streams.TopologyTestDriver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FraudDetectionTopologyTest {

    private static final Instant WINDOW_START = Instant.parse("2026-01-01T10:00:00Z");

    private TopologyTestDriver driver;
    private TestInputTopic<String, PaymentEvent> initiated;
    private TestOutputTopic<String, PaymentEvent> approved;
    private TestOutputTopic<String, PaymentEvent> flagged;

    @BeforeEach
    void setUp() {
        FraudProperties properties = new FraudProperties(Duration.ofSeconds(60), 3, new BigDecimal("1000.00"));
        TopicNames topics = new TopicNames("payment.initiated", "payment.approved", "payment.flagged");

        StreamsBuilder builder = new StreamsBuilder();
        new FraudDetectionTopology(properties, new FraudRuleService(properties), topics).buildPipeline(builder);

        Properties config = new Properties();
        config.put(StreamsConfig.APPLICATION_ID_CONFIG, "fraud-service-test");
        config.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "dummy:9092");
        config.put(StreamsConfig.STATESTORE_CACHE_MAX_BYTES_CONFIG, 0);

        driver = new TopologyTestDriver(builder.build(), config);

        JsonSerde<PaymentEvent> serde = new JsonSerde<>(PaymentEvent.class);
        initiated = driver.createInputTopic(topics.initiated(), new StringSerializer(), serde.serializer());
        approved = driver.createOutputTopic(topics.approved(), new StringDeserializer(), serde.deserializer());
        flagged = driver.createOutputTopic(topics.flagged(), new StringDeserializer(), serde.deserializer());
    }

    @AfterEach
    void tearDown() {
        driver.close();
    }

    @Test
    void fourthPaymentInSameWindowIsFlaggedForVelocity() {
        for (int i = 0; i < 4; i++) {
            initiated.pipeInput("ACC-1001", payment("ACC-1001", "10.00"), WINDOW_START.plusSeconds(i));
        }

        List<PaymentEvent> approvedEvents = approved.readValuesToList();
        List<PaymentEvent> flaggedEvents = flagged.readValuesToList();

        assertThat(approvedEvents).hasSize(3).allMatch(e -> "APPROVED".equals(e.status()));
        assertThat(flaggedEvents).singleElement().satisfies(e -> {
            assertThat(e.status()).isEqualTo("FLAGGED");
            assertThat(e.fraudReason()).isEqualTo(FraudRuleService.REASON_VELOCITY);
            assertThat(e.velocityCount()).isEqualTo(4L);
        });
    }

    @Test
    void highValuePaymentIsFlaggedImmediately() {
        initiated.pipeInput("ACC-1001", payment("ACC-1001", "1500.00"), WINDOW_START);

        assertThat(approved.isEmpty()).isTrue();
        assertThat(flagged.readValue().fraudReason()).isEqualTo(FraudRuleService.REASON_HIGH_VALUE);
    }

    @Test
    void differentAccountsAreCountedSeparately() {
        for (int i = 0; i < 4; i++) {
            String account = "ACC-100" + (i + 1);
            initiated.pipeInput(account, payment(account, "10.00"), WINDOW_START.plusSeconds(i));
        }

        assertThat(approved.readValuesToList()).hasSize(4);
        assertThat(flagged.isEmpty()).isTrue();
    }

    @Test
    void countResetsInNextWindow() {
        for (int i = 0; i < 3; i++) {
            initiated.pipeInput("ACC-1002", payment("ACC-1002", "10.00"), WINDOW_START.plusSeconds(i));
        }
        initiated.pipeInput("ACC-1002", payment("ACC-1002", "10.00"), WINDOW_START.plusSeconds(65));

        assertThat(approved.readValuesToList()).hasSize(4);
        assertThat(flagged.isEmpty()).isTrue();
    }

    @Test
    void outputCarriesEventTypeHeaderAndKeepsAccountKey() {
        initiated.pipeInput("ACC-1003", payment("ACC-1003", "10.00"), WINDOW_START);

        var record = approved.readRecord();
        assertThat(record.key()).isEqualTo("ACC-1003");
        assertThat(new String(record.headers().lastHeader("eventType").value(), StandardCharsets.UTF_8))
                .isEqualTo(PaymentEvent.TYPE_APPROVED);
    }

    private static PaymentEvent payment(String accountId, String amount) {
        return new PaymentEvent(UUID.randomUUID(), accountId, new BigDecimal(amount), "GBP", "Test Merchant",
                "INITIATED", WINDOW_START, null, null);
    }
}

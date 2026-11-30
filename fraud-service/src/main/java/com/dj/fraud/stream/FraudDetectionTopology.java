package com.dj.fraud.stream;

import com.dj.fraud.config.FraudProperties;
import com.dj.fraud.config.TopicNames;
import com.dj.fraud.event.PaymentEvent;
import com.dj.fraud.event.VelocityWindow;
import com.dj.fraud.serde.JsonSerde;
import com.dj.fraud.service.FraudRuleService;
import org.apache.kafka.common.serialization.Serde;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.common.utils.Bytes;
import org.apache.kafka.streams.KeyValue;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.Branched;
import org.apache.kafka.streams.kstream.Consumed;
import org.apache.kafka.streams.kstream.Grouped;
import org.apache.kafka.streams.kstream.KStream;
import org.apache.kafka.streams.kstream.Materialized;
import org.apache.kafka.streams.kstream.Named;
import org.apache.kafka.streams.kstream.Produced;
import org.apache.kafka.streams.kstream.TimeWindows;
import org.apache.kafka.streams.state.WindowStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class FraudDetectionTopology {

    public static final String VELOCITY_STORE = "payment-velocity-store";

    private static final Logger log = LoggerFactory.getLogger(FraudDetectionTopology.class);

    private final FraudProperties properties;
    private final FraudRuleService fraudRules;
    private final TopicNames topics;

    public FraudDetectionTopology(FraudProperties properties, FraudRuleService fraudRules, TopicNames topics) {
        this.properties = properties;
        this.fraudRules = fraudRules;
        this.topics = topics;
    }

    @Autowired
    public void buildPipeline(StreamsBuilder builder) {
        Serde<String> keySerde = Serdes.String();
        Serde<PaymentEvent> paymentSerde = new JsonSerde<>(PaymentEvent.class);
        Serde<VelocityWindow> windowSerde = new JsonSerde<>(VelocityWindow.class);

        KStream<String, PaymentEvent> payments = builder.stream(
                topics.initiated(), Consumed.with(keySerde, paymentSerde).withName("payments-source"));

        payments
                .filter((accountId, payment) -> accountId != null && payment != null, Named.as("drop-unreadable"))
                .peek((accountId, payment) -> log.debug("Checking payment {} for {} amount {}",
                        payment.paymentId(), accountId, payment.amount()), Named.as("log-incoming"))

                .groupByKey(Grouped.with("by-account", keySerde, paymentSerde))
                .windowedBy(TimeWindows.ofSizeWithNoGrace(properties.velocityWindow()))
                .aggregate(
                        VelocityWindow::empty,
                        (accountId, payment, window) -> window.add(payment),
                        Named.as("velocity-aggregate"),
                        Materialized.<String, VelocityWindow, WindowStore<Bytes, byte[]>>as(VELOCITY_STORE)
                                .withKeySerde(keySerde)
                                .withValueSerde(windowSerde))

                .toStream(Named.as("velocity-updates"))
                .map((windowedAccount, window) -> KeyValue.pair(windowedAccount.key(), fraudRules.evaluate(window)),
                        Named.as("apply-fraud-rules"))
                .peek((accountId, decision) -> log.info("Payment {} for {} -> {} (count in window: {}{})",
                        decision.paymentId(), accountId, decision.status(), decision.velocityCount(),
                        decision.fraudReason() == null ? "" : ", reason: " + decision.fraudReason()),
                        Named.as("log-decision"))
                .processValues(EventTypeHeaderProcessor::new, Named.as("set-event-type-header"))

                .split(Named.as("decision-"))
                .branch((accountId, decision) -> decision.isFlagged(),
                        Branched.withConsumer(flagged -> flagged.to(topics.flagged(),
                                Produced.with(keySerde, paymentSerde).withName("to-flagged")), "flagged"))
                .defaultBranch(
                        Branched.withConsumer(approved -> approved.to(topics.approved(),
                                Produced.with(keySerde, paymentSerde).withName("to-approved")), "approved"));
    }
}

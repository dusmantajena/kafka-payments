package com.dj.fraud.stream;

import com.dj.fraud.event.PaymentEvent;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.streams.processor.api.FixedKeyProcessor;
import org.apache.kafka.streams.processor.api.FixedKeyProcessorContext;
import org.apache.kafka.streams.processor.api.FixedKeyRecord;

import java.nio.charset.StandardCharsets;

public class EventTypeHeaderProcessor implements FixedKeyProcessor<String, PaymentEvent, PaymentEvent> {

    static final String HEADER_EVENT_TYPE = "eventType";
    static final String HEADER_SOURCE = "source";

    private FixedKeyProcessorContext<String, PaymentEvent> context;

    @Override
    public void init(FixedKeyProcessorContext<String, PaymentEvent> context) {
        this.context = context;
    }

    @Override
    public void process(FixedKeyRecord<String, PaymentEvent> record) {
        String eventType = record.value().isFlagged() ? PaymentEvent.TYPE_FLAGGED : PaymentEvent.TYPE_APPROVED;

        Headers headers = record.headers();
        headers.remove(HEADER_EVENT_TYPE);
        headers.remove(HEADER_SOURCE);
        headers.add(HEADER_EVENT_TYPE, eventType.getBytes(StandardCharsets.UTF_8));
        headers.add(HEADER_SOURCE, "fraud-service".getBytes(StandardCharsets.UTF_8));

        context.forward(record);
    }
}

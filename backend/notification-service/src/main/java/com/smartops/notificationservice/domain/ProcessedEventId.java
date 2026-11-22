package com.smartops.notificationservice.domain;

import java.io.Serializable;
import java.util.Objects;

public class ProcessedEventId implements Serializable {

    private String eventId;
    private String consumer;

    public ProcessedEventId() {
    }

    public ProcessedEventId(String eventId, String consumer) {
        this.eventId = eventId;
        this.consumer = consumer;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof ProcessedEventId other
                && Objects.equals(eventId, other.eventId) && Objects.equals(consumer, other.consumer));
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId, consumer);
    }
}

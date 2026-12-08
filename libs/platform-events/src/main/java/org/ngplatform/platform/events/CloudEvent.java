package org.ngplatform.platform.events;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * CloudEvents 1.0 structured envelope, as in contracts/common/cloudevents-envelope.yaml (LLD 6).
 * Consumers deduplicate on {@code id} through the inbox.
 *
 * @param <T> the event data, the {@code <Event>Data} schema of the publisher's asyncapi.yaml
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CloudEvent<T>(
        String specversion,
        UUID id,
        String source,
        String type,
        String subject,
        OffsetDateTime time,
        String datacontenttype,
        String traceparent,
        T data) {

    public static final String SPEC_VERSION = "1.0";
    public static final String DATA_CONTENT_TYPE = "application/json";
    public static final String CONTENT_TYPE = "application/cloudevents+json";

    public static <T> CloudEvent<T> of(UUID id, String source, String type, String subject,
                                       OffsetDateTime time, String traceparent, T data) {
        return new CloudEvent<>(SPEC_VERSION, id, source, type, subject, time, DATA_CONTENT_TYPE, traceparent, data);
    }
}

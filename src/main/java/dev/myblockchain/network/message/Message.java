package dev.myblockchain.network.message;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Objects;
import java.util.UUID;

/**
 * (Envelope Pattern) for P2P.
 */
public class Message {
    public static final int DEFAULT_VERSION = 1;

    private final int version;
    private final MessageType type;
    private final String requestId;
    private final String payload;

    @JsonCreator
    public Message(
            @JsonProperty("version") int version,
            @JsonProperty("type") MessageType type,
            @JsonProperty("requestId") String requestId,
            @JsonProperty("payload") String payload
    ) {
        if (version <= 0) {
            throw new IllegalArgumentException("Protocol version must be positive");
        }
        this.version = version;
        this.type = Objects.requireNonNull(type, "MessageType cannot be null");
        this.requestId = requestId;
        this.payload = payload != null ? payload : "";
    }

    public Message(MessageType type, String payload) {
        this(DEFAULT_VERSION, type, null, payload);
    }

    public Message(MessageType type, String requestId, String payload) {
        this(DEFAULT_VERSION, type, requestId, payload);
    }

    public static String generateRequestId() {
        return UUID.randomUUID().toString();
    }

    public int getVersion() {
        return version;
    }

    public MessageType getType() {
        return type;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getPayload() {
        return payload;
    }

    @Override
    public String toString() {
        return "Message{version=" + version + ", type=" + type +
                ", requestId='" + requestId + "', payload='" + payload + "'}";
    }
}
package dev.myblockchain.network;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

public class Message {
    private final MessageType type;
    private final String senderId;
    private final String timestamp;
    private final String payload;

    @JsonCreator
    public Message(
        @JsonProperty("type") MessageType type, 
        @JsonProperty("senderId") String senderId, 
        @JsonProperty("timestamp") String timestamp, 
        @JsonProperty("payload") String payload
    ) {
        this.type = Objects.requireNonNull(type, "Message type cannot be null");
        this.senderId = Objects.requireNonNull(senderId, "Sender ID cannot be null");
        this.timestamp = Objects.requireNonNull(timestamp, "Timestamp cannot be null");
        this.payload = payload != null ? payload : "";
    }

    public Message(MessageType type, String senderId, String payload) {
        this(type, senderId, String.valueOf(System.currentTimeMillis()), payload);
    }

    public MessageType getType() {
        return type;
    }

    public String getSenderId() {
        return senderId;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public String getPayload() {
        return payload;
    }

    @Override
    public String toString() {
        return "Message{" +
                "type=" + type +
                ", senderId='" + senderId + '\'' +
                ", timestamp='" + timestamp + '\'' +
                ", payload='" + payload + '\'' +
                '}';
    }
}

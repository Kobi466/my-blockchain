package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PongPayload(
        @JsonProperty("timestamp") long timestamp
) {
    public PongPayload() {
        this(System.currentTimeMillis());
    }
}
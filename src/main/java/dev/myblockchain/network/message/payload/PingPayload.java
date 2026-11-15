package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PingPayload(
        @JsonProperty("timestamp") long timestamp
) {
    public PingPayload() {
        this(System.currentTimeMillis());
    }
}
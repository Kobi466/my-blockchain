package dev.myblockchain.network.message.payload;

import com.fasterxml.jackson.annotation.JsonProperty;


public record GetBlocksPayload(
        @JsonProperty("fromIndex") int fromIndex,
        @JsonProperty("maxCount") int maxCount
) {
    public static final int DEFAULT_MAX_COUNT = 100;

    public GetBlocksPayload {
        if (fromIndex < 0) {
            throw new IllegalArgumentException("fromIndex cannot be negative");
        }
        if (maxCount <= 0) {
            throw new IllegalArgumentException("maxCount must be strictly positive");
        }
    }

    public GetBlocksPayload(int fromIndex) {
        this(fromIndex, DEFAULT_MAX_COUNT);
    }
}
